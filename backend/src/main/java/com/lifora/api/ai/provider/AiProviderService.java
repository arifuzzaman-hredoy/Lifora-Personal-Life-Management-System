package com.lifora.api.ai.provider;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifora.api.common.ApiException;
import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.UserPreference;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiProviderService {
    private final AiProviderConfigRepository configRepository;
    private final AiProviderModelRepository modelRepository;
    private final AiFailoverEventRepository eventRepository;
    private final AiProviderRegistry registry;
    private final AiKeyCipher cipher;
    private final AiModelCatalog catalog;
    private final PreferenceService preferenceService;
    private final ObjectMapper objectMapper;

    public record SaveProviderRequest(String apiKey, String label, Boolean enabled, Integer priority,
                                      Map<String, String> config, Boolean clearKey) {}

    public record ActivateModelRequest(Long providerConfigId, String modelId) {}

    public record SettingsRequest(Boolean autoProviderSwitch, Boolean autoModelSwitch, Boolean freeOnly,
                                  Boolean localFallback, Integer maxRetries, Integer cooldownSeconds,
                                  String preferredProvider, Boolean providerEnabled) {}

    // ------------------------------------------------------------------ Views

    Map<String, Object> view(AiProviderConfig config) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", config.getId());
        m.put("provider", config.getProvider());
        m.put("label", config.getLabel());
        m.put("enabled", config.isEnabled());
        m.put("priority", config.getPriority());
        m.put("status", config.getStatus());
        m.put("keyMask", config.getApiKeyMask());
        m.put("hasKey", config.getApiKeyEncrypted() != null);
        m.put("config", parseConfig(config.getConfigJson()));
        m.put("lastError", config.getLastError());
        m.put("lastTestedAt", config.getLastTestedAt());
        m.put("cooldownUntil", config.getCooldownUntil());
        m.put("quotaExhaustedUntil", config.getQuotaExhaustedUntil());
        m.put("requestCount", config.getRequestCount());
        m.put("failureCount", config.getFailureCount());
        m.put("rateLimitCount", config.getRateLimitCount());
        m.put("lastSuccessAt", config.getLastSuccessAt());
        m.put("health", health(config, Instant.now()));
        return m;
    }

    static String health(AiProviderConfig config, Instant now) {
        if (!config.isEnabled()) return "DISABLED";
        if ("INVALID".equals(config.getStatus())) return "KEY_INVALID";
        if (config.getQuotaExhaustedUntil() != null && config.getQuotaExhaustedUntil().isAfter(now)) return "QUOTA_EXHAUSTED";
        if (config.getCooldownUntil() != null && config.getCooldownUntil().isAfter(now)) return "COOLDOWN";
        return "AVAILABLE";
    }

    static boolean eligible(AiProviderConfig config, Instant now) {
        return "AVAILABLE".equals(health(config, now));
    }

    private Map<String, String> parseConfig(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, String>>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }

    private String writeConfig(Map<String, String> config) {
        try {
            return objectMapper.writeValueAsString(config == null ? Map.of() : config);
        } catch (Exception e) {
            throw ApiException.badRequest("Invalid provider configuration");
        }
    }

    // ------------------------------------------------------------------ Overview

    public Map<String, Object> overview(Long userId) {
        UserPreference pref = preferenceService.getOrCreate(userId);
        List<AiProviderConfig> configs = configRepository.findByUserIdOrderByPriorityAscIdAsc(userId);
        List<AiProviderModel> models = modelRepository.findByUserIdOrderByProviderAscDisplayNameAscModelIdAsc(userId);

        List<Map<String, Object>> providers = new ArrayList<>();
        for (AiProviderDefinition definition : registry.definitions()) {
            List<AiProviderConfig> mine = configs.stream().filter(c -> definition.id().equals(c.getProvider())).toList();
            long modelCount = models.stream().filter(m -> definition.id().equals(m.getProvider())).count();
            long freeCount = models.stream().filter(m -> definition.id().equals(m.getProvider()) && Boolean.TRUE.equals(m.getFree())).count();
            Map<String, Object> card = new LinkedHashMap<>();
            card.put("definition", definition);
            card.put("configured", !mine.isEmpty());
            card.put("enabled", mine.stream().anyMatch(AiProviderConfig::isEnabled));
            card.put("status", mine.isEmpty() ? "UNCONFIGURED" : mine.get(0).getStatus());
            card.put("health", mine.isEmpty() ? "UNCONFIGURED" : health(mine.get(0), Instant.now()));
            card.put("keyMask", mine.isEmpty() ? null : mine.get(0).getApiKeyMask());
            card.put("configs", mine.stream().map(this::view).toList());
            card.put("modelCount", modelCount);
            card.put("freeModelCount", freeCount);
            providers.add(card);
        }

        Map<String, Object> active = new LinkedHashMap<>();
        AiProviderConfig activeConfig = pref.getAiActiveProviderConfigId() == null ? null
                : configRepository.findByIdAndUserId(pref.getAiActiveProviderConfigId(), userId).orElse(null);
        active.put("providerConfigId", activeConfig == null ? null : activeConfig.getId());
        active.put("provider", activeConfig == null ? null : activeConfig.getProvider());
        active.put("model", pref.getAiActiveModel());
        active.put("health", activeConfig == null ? "NOT_SELECTED" : health(activeConfig, Instant.now()));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("providers", providers);
        out.put("active", active);
        out.put("settings", settingsView(pref));
        out.put("localEngineAvailable", true);
        out.put("legacyProviderConfigured", pref.getAiBaseUrl() != null && !pref.getAiBaseUrl().isBlank());
        out.put("modelCounts", Map.of(
                "total", models.size(),
                "free", models.stream().filter(m -> Boolean.TRUE.equals(m.getFree())).count(),
                "paid", models.stream().filter(m -> Boolean.FALSE.equals(m.getFree())).count(),
                "unknown", models.stream().filter(m -> m.getFree() == null).count()));
        out.put("catalogReviewedOn", AiModelCatalog.CATALOG_REVIEWED_ON);
        out.put("recentEvents", eventRepository.findTop30ByUserIdOrderByIdDesc(userId).stream().limit(8).toList());
        out.put("now", Instant.now());
        return out;
    }

    // ------------------------------------------------------------------ Config CRUD

    @Transactional
    public Map<String, Object> create(Long userId, String providerId, SaveProviderRequest request) {
        AiProviderDefinition definition = registry.find(providerId).orElseThrow(() -> ApiException.badRequest("Unknown AI provider: " + providerId)).definition();
        if (request == null || request.apiKey() == null || request.apiKey().isBlank()) {
            throw ApiException.badRequest("An API key is required");
        }
        validateConfig(definition, request.config());
        AiProviderConfig config = new AiProviderConfig();
        config.setUserId(userId);
        config.setProvider(providerId);
        apply(config, request, definition, true);
        if (request.priority() == null) {
            int max = configRepository.findByUserIdOrderByPriorityAscIdAsc(userId).stream().mapToInt(AiProviderConfig::getPriority).max().orElse(0);
            config.setPriority(Math.min(1000, max + 10));
        }
        return view(configRepository.save(config));
    }

    @Transactional
    public Map<String, Object> update(Long userId, Long id, SaveProviderRequest request) {
        AiProviderConfig config = owned(userId, id);
        AiProviderDefinition definition = registry.require(config.getProvider()).definition();
        if (request != null) {
            validateConfig(definition, request.config() == null ? parseConfig(config.getConfigJson()) : merge(request.config(), config));
            apply(config, request, definition, false);
        }
        return view(configRepository.save(config));
    }

    private Map<String, String> merge(Map<String, String> requested, AiProviderConfig config) {
        Map<String, String> merged = new LinkedHashMap<>(parseConfig(config.getConfigJson()));
        requested.forEach((key, value) -> {
            if (value == null || value.isBlank()) merged.remove(key);
            else merged.put(key, value.trim());
        });
        return merged;
    }

    private void apply(AiProviderConfig config, SaveProviderRequest request, AiProviderDefinition definition, boolean creating) {
        if (request.apiKey() != null && !request.apiKey().isBlank()) {
            String key = request.apiKey().trim();
            config.setApiKeyEncrypted(cipher.encrypt(key));
            config.setApiKeyMask(AiKeyCipher.mask(key));
            config.setStatus("CONFIGURED");
            config.setLastError(null);
            config.setCooldownUntil(null);
            config.setQuotaExhaustedUntil(null);
        } else if (Boolean.TRUE.equals(request.clearKey())) {
            config.setApiKeyEncrypted(null);
            config.setApiKeyMask(null);
            config.setStatus("UNCONFIGURED");
        } else if (creating) {
            throw ApiException.badRequest("An API key is required");
        }
        if (request.label() != null) config.setLabel(request.label().trim().isEmpty() ? null : request.label().trim());
        if (request.enabled() != null) config.setEnabled(request.enabled());
        if (request.priority() != null) config.setPriority(Math.max(1, Math.min(1000, request.priority())));
        if (request.config() != null) {
            Map<String, String> merged = merge(request.config(), config);
            config.setConfigJson(merged.isEmpty() ? null : writeConfig(merged));
        }
        if (definition.configFields().stream().anyMatch(AiProviderDefinition.ConfigField::secret) && parseConfig(config.getConfigJson()).isEmpty()) {
            throw ApiException.badRequest(definition.name() + " needs a secret configuration value");
        }
    }

    private void validateConfig(AiProviderDefinition definition, Map<String, String> config) {
        Map<String, String> values = config == null ? Map.of() : config;
        for (AiProviderDefinition.ConfigField field : definition.configFields()) {
            String value = values.get(field.key());
            if (field.required() && (value == null || value.isBlank())) {
                throw ApiException.badRequest(definition.name() + ": " + field.label() + " is required");
            }
        }
    }

    @Transactional
    public void delete(Long userId, Long id) {
        AiProviderConfig config = owned(userId, id);
        modelRepository.deleteByProviderConfigIdAndUserId(id, userId);
        configRepository.delete(config);
        UserPreference pref = preferenceService.getOrCreate(userId);
        if (id.equals(pref.getAiActiveProviderConfigId())) {
            pref.setAiActiveProviderConfigId(null);
            pref.setAiActiveModel(null);
            preferenceService.save(pref);
        }
    }

    AiProviderConfig owned(Long userId, Long id) {
        return configRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Provider configuration not found"));
    }

    // ------------------------------------------------------------------ Test & models

    public Map<String, Object> test(Long userId, Long id) {
        AiProviderConfig config = owned(userId, id);
        if (config.getApiKeyEncrypted() == null) throw ApiException.badRequest("Add an API key first");
        AiProviderAdapter adapter = registry.require(config.getProvider());
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            adapter.testConnection(credentials(config));
            config.setStatus("CONNECTED");
            config.setLastError(null);
            config.setLastTestedAt(Instant.now());
            config.setCooldownUntil(null);
            config.setQuotaExhaustedUntil(null);
            configRepository.save(config);
            result.put("ok", true);
            result.put("message", "Connection successful");
        } catch (AiProviderException e) {
            config.setStatus(e.getKind() == AiProviderException.Kind.AUTH ? "INVALID" : "ERROR");
            config.setLastError((e.getKind() + ": " + e.getMessage()).substring(0, Math.min(300, (e.getKind() + ": " + e.getMessage()).length())));
            config.setLastTestedAt(Instant.now());
            configRepository.save(config);
            result.put("ok", false);
            result.put("kind", e.getKind().name());
            result.put("message", e.getMessage());
        } catch (RuntimeException e) {
            config.setStatus("ERROR");
            config.setLastError("Unexpected error: " + e.getClass().getSimpleName());
            config.setLastTestedAt(Instant.now());
            configRepository.save(config);
            result.put("ok", false);
            result.put("kind", "UNKNOWN");
            result.put("message", "Unexpected error while contacting the provider");
        }
        result.put("config", view(config));
        return result;
    }

    @Transactional
    public Map<String, Object> refreshModels(Long userId, Long id) {
        AiProviderConfig config = owned(userId, id);
        if (config.getApiKeyEncrypted() == null) throw ApiException.badRequest("Add an API key first");
        AiProviderAdapter adapter = registry.require(config.getProvider());
        List<AiModelInfo> discovered;
        try {
            discovered = adapter.discoverModels(credentials(config));
        } catch (AiProviderException e) {
            config.setLastError((e.getKind() + ": " + e.getMessage()).substring(0, Math.min(300, (e.getKind() + ": " + e.getMessage()).length())));
            configRepository.save(config);
            throw ApiException.badRequest("Model discovery failed: " + e.getMessage());
        }
        modelRepository.deleteByUserIdAndProvider(userId, config.getProvider());
        Instant now = Instant.now();
        int saved = 0;
        for (AiModelInfo info : discovered) {
            if (info.id() == null || info.id().isBlank()) continue;
            AiModelInfo curated = catalog.apply(config.getProvider(), info);
            AiProviderModel model = new AiProviderModel();
            model.setUserId(userId);
            model.setProviderConfigId(config.getId());
            model.setProvider(config.getProvider());
            model.setModelId(curated.id().length() > 200 ? curated.id().substring(0, 200) : curated.id());
            model.setDisplayName(curated.name() == null ? curated.id() : curated.name().substring(0, Math.min(200, curated.name().length())));
            model.setContextWindow(curated.contextWindow());
            model.setSupportsTools(curated.supportsTools());
            model.setSupportsReasoning(curated.supportsReasoning());
            model.setMultimodal(curated.multimodal());
            model.setFree(curated.free());
            if (curated.free() != null) model.setFreeVerifiedAt(now);
            model.setSource(curated.freeNote() != null && curated.freeNote().contains("catalog") ? "CURATED" : "DISCOVERED");
            modelRepository.save(model);
            saved++;
        }
        config.setStatus("CONNECTED");
        config.setLastTestedAt(now);
        config.setLastError(null);
        configRepository.save(config);
        return Map.of("discovered", discovered.size(), "saved", saved, "free", modelRepository.findByUserIdOrderByProviderAscDisplayNameAscModelIdAsc(userId).stream().filter(m -> config.getProvider().equals(m.getProvider()) && Boolean.TRUE.equals(m.getFree())).count());
    }

    public List<Map<String, Object>> models(Long userId, String provider, boolean freeOnly, String search) {
        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        return modelRepository.findByUserIdOrderByProviderAscDisplayNameAscModelIdAsc(userId).stream()
                .filter(m -> provider == null || provider.isBlank() || provider.equals(m.getProvider()))
                .filter(m -> !freeOnly || Boolean.TRUE.equals(m.getFree()))
                .filter(m -> query.isEmpty() || (m.getModelId() + " " + Objects.toString(m.getDisplayName(), "")).toLowerCase(Locale.ROOT).contains(query))
                .map(m -> {
                    Map<String, Object> view = new LinkedHashMap<>();
                    view.put("id", m.getId());
                    view.put("providerConfigId", m.getProviderConfigId());
                    view.put("provider", m.getProvider());
                    view.put("modelId", m.getModelId());
                    view.put("displayName", m.getDisplayName());
                    view.put("contextWindow", m.getContextWindow());
                    view.put("supportsTools", m.isSupportsTools());
                    view.put("supportsReasoning", m.isSupportsReasoning());
                    view.put("multimodal", m.isMultimodal());
                    view.put("free", m.getFree());
                    view.put("freeVerifiedAt", m.getFreeVerifiedAt());
                    view.put("source", m.getSource());
                    return view;
                }).toList();
    }

    @Transactional
    public Map<String, Object> activate(Long userId, ActivateModelRequest request) {
        if (request == null || request.providerConfigId() == null || request.modelId() == null || request.modelId().isBlank()) {
            throw ApiException.badRequest("providerConfigId and modelId are required");
        }
        AiProviderConfig config = owned(userId, request.providerConfigId());
        AiProviderModel model = modelRepository.findFirstByUserIdAndProviderAndModelId(userId, config.getProvider(), request.modelId())
                .orElseThrow(() -> ApiException.notFound("Model not found in your catalog. Refresh models first."));
        UserPreference pref = preferenceService.getOrCreate(userId);
        // Free-only mode is a hard policy, not a user preference: paid and unknown models are always rejected.
        if (!Boolean.TRUE.equals(model.getFree())) {
            throw ApiException.badRequest("Only models verified as zero-cost can be activated (this model is "
                    + (Boolean.FALSE.equals(model.getFree()) ? "paid" : "unverified") + ")");
        }
        pref.setAiActiveProviderConfigId(config.getId());
        pref.setAiActiveModel(model.getModelId());
        pref.setAiProviderEnabled(true);
        pref.setAiFreeOnly(true);
        preferenceService.save(pref);
        return Map.of("provider", config.getProvider(), "model", model.getModelId(), "free", true);
    }

    // ------------------------------------------------------------------ Settings & dashboard

    public Map<String, Object> settingsView(UserPreference pref) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("autoProviderSwitch", pref.isAiAutoProviderSwitch());
        m.put("autoModelSwitch", pref.isAiAutoModelSwitch());
        // Free-only is a hard policy; it is reported as always on.
        m.put("freeOnly", true);
        m.put("localFallback", pref.isAiLocalFallback());
        m.put("maxRetries", pref.getAiMaxRetries());
        m.put("cooldownSeconds", pref.getAiCooldownSeconds());
        m.put("preferredProvider", pref.getAiPreferredProvider());
        m.put("providerEnabled", pref.isAiProviderEnabled());
        m.put("activeProviderConfigId", pref.getAiActiveProviderConfigId());
        m.put("activeModel", pref.getAiActiveModel());
        return m;
    }

    @Transactional
    public Map<String, Object> updateSettings(Long userId, SettingsRequest request) {
        UserPreference pref = preferenceService.getOrCreate(userId);
        if (request == null) return settingsView(pref);
        if (request.autoProviderSwitch() != null) pref.setAiAutoProviderSwitch(request.autoProviderSwitch());
        if (request.autoModelSwitch() != null) pref.setAiAutoModelSwitch(request.autoModelSwitch());
        // The free-only policy cannot be disabled (strict zero-cost enforcement).
        pref.setAiFreeOnly(true);
        if (request.localFallback() != null) pref.setAiLocalFallback(request.localFallback());
        if (request.maxRetries() != null) pref.setAiMaxRetries(Math.max(0, Math.min(10, request.maxRetries())));
        if (request.cooldownSeconds() != null) pref.setAiCooldownSeconds(Math.max(5, Math.min(3600, request.cooldownSeconds())));
        if (request.preferredProvider() != null) {
            String provider = request.preferredProvider().trim();
            if (!provider.isEmpty() && !registry.ids().contains(provider)) throw ApiException.badRequest("Unknown AI provider: " + provider);
            pref.setAiPreferredProvider(provider.isEmpty() ? null : provider);
        }
        if (request.providerEnabled() != null) pref.setAiProviderEnabled(request.providerEnabled());
        preferenceService.save(pref);
        return settingsView(pref);
    }

    public Map<String, Object> failover(Long userId) {
        UserPreference pref = preferenceService.getOrCreate(userId);
        Instant now = Instant.now();
        List<AiProviderConfig> configs = configRepository.findByUserIdOrderByPriorityAscIdAsc(userId);
        List<Map<String, Object>> health = configs.stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("provider", c.getProvider());
            m.put("label", c.getLabel());
            m.put("priority", c.getPriority());
            m.put("enabled", c.isEnabled());
            m.put("health", health(c, now));
            m.put("status", c.getStatus());
            m.put("lastError", c.getLastError());
            m.put("cooldownUntil", c.getCooldownUntil());
            m.put("quotaExhaustedUntil", c.getQuotaExhaustedUntil());
            m.put("requestCount", c.getRequestCount());
            m.put("failureCount", c.getFailureCount());
            m.put("rateLimitCount", c.getRateLimitCount());
            m.put("lastSuccessAt", c.getLastSuccessAt());
            return m;
        }).toList();
        AiProviderConfig active = pref.getAiActiveProviderConfigId() == null ? null
                : configs.stream().filter(c -> c.getId().equals(pref.getAiActiveProviderConfigId())).findFirst().orElse(null);
        AiProviderConfig next = configs.stream().filter(c -> !c.getId().equals(pref.getAiActiveProviderConfigId()) && eligible(c, now)).findFirst().orElse(null);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("settings", settingsView(pref));
        out.put("activeProvider", active == null ? null : active.getProvider());
        out.put("activeModel", pref.getAiActiveModel());
        out.put("activeHealth", active == null ? "NOT_SELECTED" : health(active, now));
        out.put("nextProvider", next == null ? null : next.getProvider());
        out.put("providers", health);
        out.put("events", eventRepository.findTop30ByUserIdOrderByIdDesc(userId));
        out.put("quotaNote", "Providers do not expose reliable remaining-quota APIs. LIFORA records quota exhaustion only from real 402/429 responses and never fabricates remaining values.");
        return out;
    }

    @Transactional
    public Map<String, Object> reset(Long userId, Long id) {
        AiProviderConfig config = owned(userId, id);
        config.setCooldownUntil(null);
        config.setQuotaExhaustedUntil(null);
        config.setLastError(null);
        if (!"CONNECTED".equals(config.getStatus())) config.setStatus(config.getApiKeyEncrypted() == null ? "UNCONFIGURED" : "CONFIGURED");
        configRepository.save(config);
        return view(config);
    }

    AiProviderCredentials credentials(AiProviderConfig config) {
        String key = config.getApiKeyEncrypted() == null ? null : cipher.decrypt(config.getApiKeyEncrypted());
        return new AiProviderCredentials(key, parseConfig(config.getConfigJson()));
    }
}
