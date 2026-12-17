package com.lifora.api.ai.provider;

import java.util.Map;

/** Decrypted credentials for one provider call. Never logged or serialized. */
public record AiProviderCredentials(String apiKey, Map<String, String> config) {
    public String config(String key) {
        return config == null ? null : config.get(key);
    }
}
