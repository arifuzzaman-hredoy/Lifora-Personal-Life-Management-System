package com.lifora.api.ai.provider;

import java.util.List;

/** One real provider integration. Implementations are Spring beans and are auto-registered. */
public interface AiProviderAdapter {
    AiProviderDefinition definition();

    /** Fetches the provider's current model list. May throw {@link AiProviderException}. */
    List<AiModelInfo> discoverModels(AiProviderCredentials credentials);

    /** Performs a real authenticated request; throws {@link AiProviderException} when the key is unusable. */
    void testConnection(AiProviderCredentials credentials);

    AiChatResponse chat(AiProviderCredentials credentials, AiChatRequest request);
}
