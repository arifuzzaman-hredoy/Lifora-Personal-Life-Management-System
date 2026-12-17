package com.lifora.api.ai.provider;

import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.UserPreference;
import com.lifora.api.config.LiforaProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Server-side routing across the user's configured AI providers.
 *
 * The gateway only swaps the *provider* of a request: the conversation, system prompt, history,
 * memories and tool state are supplied by the caller and passed unchanged, so a switch is
 * transparent. Tool execution stays in the local engine before any provider call, which is why a
 * failover can never execute a tool twice.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AiGateway {
    private final AiProviderConfigRepository configRepository;
    private final AiProviderModelRepository modelRepository;
    private final AiFailoverEventRepository eventRepository;
    private final AiProviderRegistry registry;
    private final AiProviderService providerService;
    private final PreferenceService preferenceService;
    private final LiforaProperties properties;

    /** Upper bound on provider calls per user request so a failing library cannot stall the chat. */
    private static final int MAX_TOTAL_ATTEMPTS = 8;
    private static final int MAX_MODELS_PER_PROVIDER = 3;

    public record GatewayReply(String text, String provider, String model, List<String> notices) {}

    /**
     * Tries the configured providers in priority order and returns the first successful reply,
     * or null when every provider failed (the caller then uses the local engine).
     */
    public GatewayReply chat(Long userId, List<AiChatRequest.AiChatMessage> messages, String systemPrompt,
                             boolean requireTools, boolean requireMultimodal) {
        UserPreference pref = preferenceService.getOrCreate(userId);
        if (!pref.isAiProviderEnabled()) return null;
        List<AiProviderConfig> configs = new ArrayList<>(configRepository.findByUserIdAndEnabledTrueOrderByPriorityAscIdAsc(userId));
        if (configs.isEmpty()) return null;
        configs.sort(Comparator.comparingInt(c -> rank(c, pref)));

        List<String> notices = new ArrayList<>();
        String failedProvider = null;
        String failedModel = null;
        String failedReason = null;
        String failedDetail = null;
        boolean attempted = false;
        int attempts = 0;
        int maxTokens = Math.max(1024, properties.getAi().getMaxOutputTokens());

        for (AiProviderConfig config : configs) {
            if (attempts >= MAX_TOTAL_ATTEMPTS) break;
            if (!AiProviderService.eligible(config, Instant.now())) continue;
            AiProviderAdapter adapter = registry.find(config.getProvider()).orElse(null);
            if (adapter == null) continue;
            List<AiProviderModel> models = eligibleModels(userId, config, pref, requireTools, requireMultimodal);
            if (models.size() > MAX_MODELS_PER_PROVIDER) models = models.subList(0, MAX_MODELS_PER_PROVIDER);
            if (models.isEmpty()) continue;
            AiProviderCredentials credentials;
            try {
                credentials = providerService.credentials(config);
            } catch (Exception e) {
                markInvalid(config, "Stored API key could not be decrypted - add it again");
                continue;
            }
            for (AiProviderModel model : models) {
                if (attempts >= MAX_TOTAL_ATTEMPTS) break;
                // Re-check right before the request: no paid or unknown model may ever be sent.
                if (!Boolean.TRUE.equals(model.getFree())) continue;
                attempted = true;
                attempts++;
                AiChatRequest request = new AiChatRequest(model.getModelId(), messages, systemPrompt, requireTools, requireMultimodal, maxTokens, 0.4);
                try {
                    AiChatResponse response = adapter.chat(credentials, request);
                    onSuccess(config);
                    if (failedProvider != null) {
                        saveEvent(userId, failedProvider, failedModel, config.getProvider(), model.getModelId(), failedReason, failedDetail);
                    }
                    return new GatewayReply(response.text(), config.getProvider(), model.getModelId(), notices);
                } catch (AiProviderException e) {
                    recordFailure(config, pref, e);
                    failedProvider = config.getProvider();
                    failedModel = model.getModelId();
                    failedReason = e.getKind().name();
                    failedDetail = e.getMessage();
                    notices.add(notice(config.getProvider(), e));
                    if (e.getKind() == AiProviderException.Kind.RATE_LIMIT
                            && e.getRetryAfterSeconds() != null && e.getRetryAfterSeconds() <= 2
                            && pref.getAiMaxRetries() > 0) {
                        try {
                            Thread.sleep(e.getRetryAfterSeconds() * 1000L);
                            AiChatResponse retry = adapter.chat(credentials, request);
                            onSuccess(config);
                            return new GatewayReply(retry.text(), config.getProvider(), model.getModelId(), notices);
                        } catch (AiProviderException retryError) {
                            recordFailure(config, pref, retryError);
                            failedReason = retryError.getKind().name();
                            failedDetail = retryError.getMessage();
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                        }
                    }
                    break;
                } catch (Exception e) {
                    log.warn("AI provider {} failed unexpectedly: {}", config.getProvider(), e.getClass().getSimpleName());
                    recordFailure(config, pref, new AiProviderException(AiProviderException.Kind.UNKNOWN, "Unexpected provider error"));
                    failedProvider = config.getProvider();
                    failedModel = model.getModelId();
                    failedReason = "UNKNOWN";
                    failedDetail = "Unexpected provider error";
                    break;
                }
            }
        }

        if (attempted) {
            notices.add("All configured free AI providers are currently unavailable. Using the Local AI Engine.");
            if (failedProvider != null && pref.isAiLocalFallback()) {
                saveEvent(userId, failedProvider, failedModel, "local", "local-engine", failedReason, failedDetail);
            }
        }
        return null;
    }

    private int rank(AiProviderConfig config, UserPreference pref) {
        int rank = config.getPriority();
        // Stay on the provider the user is already using while it is healthy; the preferred
        // provider only leads the failover order when there is no active configuration.
        if (config.getId().equals(pref.getAiActiveProviderConfigId())) rank -= 10_000;
        if (config.getProvider().equals(pref.getAiPreferredProvider())) rank -= 5_000;
        return rank;
    }

    private List<AiProviderModel> eligibleModels(Long userId, AiProviderConfig config, UserPreference pref,
                                                 boolean requireTools, boolean requireMultimodal) {
        List<AiProviderModel> models = new ArrayList<>(modelRepository.findByProviderConfigIdAndUserIdOrderByModelIdAsc(config.getId(), userId));
        models.removeIf(model -> {
            // Strict free-only policy: automatic routing only ever uses models whose zero cost has
            // been verified. Paid and unknown models are rejected regardless of user settings.
            if (!Boolean.TRUE.equals(model.getFree())) return true;
            if (requireTools && !model.isSupportsTools()) return true;
            if (requireMultimodal && !model.isMultimodal()) return true;
            return false;
        });
        boolean activeConfig = config.getId().equals(pref.getAiActiveProviderConfigId());
        models.sort(Comparator
                .comparing((AiProviderModel m) -> !(activeConfig && m.getModelId().equals(pref.getAiActiveModel())))
                .thenComparing(m -> !Boolean.TRUE.equals(m.getFree()))
                .thenComparing(AiProviderModel::getModelId));
        if (!pref.isAiAutoModelSwitch() && activeConfig) {
            List<AiProviderModel> primary = models.stream().filter(m -> m.getModelId().equals(pref.getAiActiveModel())).toList();
            if (!primary.isEmpty()) return primary;
        }
        return models;
    }

    private void onSuccess(AiProviderConfig config) {
        Instant now = Instant.now();
        config.setRequestCount(config.getRequestCount() + 1);
        config.setLastSuccessAt(now);
        config.setCooldownUntil(null);
        config.setQuotaExhaustedUntil(null);
        config.setLastError(null);
        config.setStatus("CONNECTED");
        configRepository.save(config);
    }

    private void recordFailure(AiProviderConfig config, UserPreference pref, AiProviderException error) {
        Instant now = Instant.now();
        config.setFailureCount(config.getFailureCount() + 1);
        int cooldown = Math.max(pref.getAiCooldownSeconds(), error.getRetryAfterSeconds() == null ? 0 : error.getRetryAfterSeconds());
        switch (error.getKind()) {
            case QUOTA -> {
                config.setQuotaExhaustedUntil(now.plusSeconds(error.getRetryAfterSeconds() == null ? 3600 : error.getRetryAfterSeconds()));
                config.setLastError("Free quota exhausted - the provider will be retried when its window resets");
            }
            case RATE_LIMIT -> {
                config.setRateLimitCount(config.getRateLimitCount() + 1);
                config.setCooldownUntil(now.plusSeconds(cooldown));
                config.setLastError("Rate limited by the provider");
            }
            case AUTH -> {
                config.setStatus("INVALID");
                config.setLastError("API key rejected - update it in Settings");
            }
            case UNAVAILABLE -> {
                config.setCooldownUntil(now.plusSeconds(cooldown));
                config.setLastError("Provider temporarily unavailable");
            }
            case MODEL_UNAVAILABLE -> config.setLastError("Model unavailable");
            default -> config.setLastError(error.getMessage() == null ? "Provider request failed" : error.getMessage());
        }
        configRepository.save(config);
    }

    private void markInvalid(AiProviderConfig config, String message) {
        config.setStatus("INVALID");
        config.setLastError(message);
        configRepository.save(config);
    }

    private void saveEvent(Long userId, String fromProvider, String fromModel, String toProvider, String toModel, String reason, String detail) {
        AiFailoverEvent event = new AiFailoverEvent();
        event.setUserId(userId);
        event.setFromProvider(trim(fromProvider, 40));
        event.setFromModel(trim(fromModel, 200));
        event.setToProvider(trim(toProvider, 40));
        event.setToModel(trim(toModel, 200));
        event.setReason(trim(reason, 40));
        event.setDetail(trim(detail, 300));
        eventRepository.save(event);
    }

    private static String trim(String value, int max) {
        if (value == null) return null;
        return value.length() > max ? value.substring(0, max) : value;
    }

    private static String notice(String provider, AiProviderException error) {
        String name = provider == null ? "Provider" : Character.toUpperCase(provider.charAt(0)) + provider.substring(1);
        return switch (error.getKind()) {
            case QUOTA -> name + " free quota exhausted. Automatically switching to the next available provider.";
            case RATE_LIMIT -> name + " is rate limited. Switching to the next available provider.";
            case AUTH -> name + " API key was rejected. Trying another configured provider.";
            case UNAVAILABLE -> name + " is temporarily unavailable. Switching to the next available provider.";
            case MODEL_UNAVAILABLE -> name + " model is unavailable. Trying another model.";
            default -> name + " request failed. Trying another provider.";
        };
    }
}
