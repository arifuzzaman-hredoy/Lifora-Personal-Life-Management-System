package com.lifora.api.ai.provider;

import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.UserPreference;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

/** Real runtime diagnostics for the AI provider stack (no fabricated health or quota values). */
@Service
@RequiredArgsConstructor
public class AiDiagnosticsService {
    private final AiProviderConfigRepository configRepository;
    private final AiProviderModelRepository modelRepository;
    private final AiFailoverEventRepository eventRepository;
    private final PreferenceService preferenceService;

    public Map<String, Object> diagnostics(Long userId) {
        UserPreference pref = preferenceService.getOrCreate(userId);
        Instant now = Instant.now();
        List<AiProviderConfig> configs = configRepository.findByUserIdOrderByPriorityAscIdAsc(userId);
        AiProviderConfig active = pref.getAiActiveProviderConfigId() == null ? null
                : configs.stream().filter(c -> c.getId().equals(pref.getAiActiveProviderConfigId())).findFirst().orElse(null);

        List<Map<String, Object>> providers = new ArrayList<>();
        for (AiProviderConfig config : configs) {
            long freeModels = modelRepository.findByProviderConfigIdAndUserIdOrderByModelIdAsc(config.getId(), userId).stream()
                    .filter(m -> Boolean.TRUE.equals(m.getFree())).count();
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("provider", config.getProvider());
            p.put("label", config.getLabel());
            p.put("priority", config.getPriority());
            p.put("enabled", config.isEnabled());
            p.put("health", AiProviderService.health(config, now));
            p.put("status", config.getStatus());
            p.put("lastError", config.getLastError());
            p.put("cooldownUntil", config.getCooldownUntil());
            p.put("quotaUntil", config.getQuotaExhaustedUntil());
            p.put("freeModels", freeModels);
            p.put("requestCount", config.getRequestCount());
            p.put("failureCount", config.getFailureCount());
            p.put("rateLimitCount", config.getRateLimitCount());
            p.put("lastSuccessAt", config.getLastSuccessAt());
            providers.add(p);
        }

        List<AiFailoverEvent> events = eventRepository.findTop30ByUserIdOrderByIdDesc(userId);
        AiFailoverEvent last = events.isEmpty() ? null : events.get(0);
        Map<String, Object> lastEvent = null;
        if (last != null) {
            lastEvent = new LinkedHashMap<>();
            lastEvent.put("fromProvider", last.getFromProvider());
            lastEvent.put("fromModel", last.getFromModel());
            lastEvent.put("toProvider", last.getToProvider());
            lastEvent.put("toModel", last.getToModel());
            lastEvent.put("reason", last.getReason());
            lastEvent.put("detail", last.getDetail());
            lastEvent.put("createdAt", last.getCreatedAt());
        }

        String lastFailure = last != null ? last.getReason()
                : configs.stream().map(AiProviderConfig::getLastError).filter(Objects::nonNull).findFirst().orElse(null);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("activeProvider", active == null ? null : active.getProvider());
        out.put("activeModel", pref.getAiActiveModel());
        out.put("activeHealth", active == null ? "NOT_SELECTED" : AiProviderService.health(active, now));
        out.put("configuredProviders", configs.size());
        out.put("availableProviders", configs.stream().filter(c -> AiProviderService.eligible(c, now)).count());
        out.put("providers", providers);
        out.put("lastFailover", lastEvent);
        out.put("lastFailureReason", lastFailure);
        out.put("fallback", pref.isAiLocalFallback() ? "Local AI Engine" : "None (local fallback disabled)");
        out.put("localAvailable", true);
        out.put("freeOnly", true);
        out.put("autoProviderSwitch", pref.isAiAutoProviderSwitch());
        out.put("autoModelSwitch", pref.isAiAutoModelSwitch());
        out.put("quotaNote", "Remaining quota is not exposed by the providers; LIFORA only records real 402/429 responses.");
        out.put("generatedAt", now);
        return out;
    }
}
