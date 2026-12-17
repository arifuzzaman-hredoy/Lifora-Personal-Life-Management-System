package com.lifora.api.ai.provider;

import java.util.List;

/** Static metadata about a supported AI provider, rendered by the provider library UI. */
public record AiProviderDefinition(
        String id,
        String name,
        String description,
        String website,
        String signupUrl,
        String docsUrl,
        String apiEndpoint,
        String authMethod,
        String protocol,
        String freeTier,
        boolean supportsModelDiscovery,
        boolean supportsTools,
        List<ConfigField> configFields) {

    /** A provider-specific configuration value (for example a Cloudflare account id). */
    public record ConfigField(String key, String label, String placeholder, boolean required, boolean secret) {}

    public static List<ConfigField> noFields() {
        return List.of();
    }
}
