package com.lifora.api.ai.provider;

import com.lifora.api.common.ApiException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Every {@link AiProviderAdapter} bean is registered here by its stable provider id. */
@Component
public class AiProviderRegistry {
    private final Map<String, AiProviderAdapter> adapters = new LinkedHashMap<>();

    public AiProviderRegistry(List<AiProviderAdapter> adapters) {
        for (AiProviderAdapter adapter : adapters) {
            this.adapters.put(adapter.definition().id(), adapter);
        }
    }

    public Optional<AiProviderAdapter> find(String providerId) {
        return Optional.ofNullable(providerId == null ? null : adapters.get(providerId));
    }

    public AiProviderAdapter require(String providerId) {
        return find(providerId).orElseThrow(() -> ApiException.badRequest("Unknown AI provider: " + providerId));
    }

    public List<AiProviderDefinition> definitions() {
        return adapters.values().stream().map(AiProviderAdapter::definition).toList();
    }

    public List<String> ids() {
        return List.copyOf(adapters.keySet());
    }
}
