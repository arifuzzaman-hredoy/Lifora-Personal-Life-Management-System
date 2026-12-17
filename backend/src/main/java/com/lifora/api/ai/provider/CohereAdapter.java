package com.lifora.api.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class CohereAdapter implements AiProviderAdapter {
    private static final String BASE = "https://api.cohere.com";

    protected String baseUrl() { return BASE; }

    @Override
    public AiProviderDefinition definition() {
        return new AiProviderDefinition(
                "cohere", "Cohere",
                "Cohere's Command models through the native Cohere API.",
                "https://cohere.com", "https://dashboard.cohere.com/api-keys", "https://docs.cohere.com",
                BASE, "Bearer API key", "Cohere native Chat API",
                "Trial keys have rate-limited free usage; production keys are billed by Cohere.",
                true, true, AiProviderDefinition.noFields());
    }

    private Map<String, String> headers(AiProviderCredentials credentials) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + credentials.apiKey());
        headers.put("Content-Type", "application/json");
        headers.put("User-Agent", "LIFORA/1.0");
        return headers;
    }

    @Override
    public List<AiModelInfo> discoverModels(AiProviderCredentials credentials) {
        JsonNode root = AiHttpSupport.getJson(baseUrl() + "/v1/models?page_size=100", headers(credentials));
        List<AiModelInfo> models = new ArrayList<>();
        for (JsonNode raw : root.path("models")) {
            String name = raw.path("name").asText("");
            if (name.isBlank()) continue;
            boolean chat = raw.path("endpoints").toString().toLowerCase(java.util.Locale.ROOT).contains("chat");
            if (!chat) continue;
            Long context = raw.path("context_length").isNumber() ? raw.path("context_length").asLong() : null;
            String lower = name.toLowerCase(java.util.Locale.ROOT);
            models.add(new AiModelInfo(name, name, context, true, lower.contains("reason"), lower.contains("vision"), null, null));
        }
        return models;
    }

    @Override
    public void testConnection(AiProviderCredentials credentials) {
        discoverModels(credentials);
    }

    @Override
    public AiChatResponse chat(AiProviderCredentials credentials, AiChatRequest request) {
        List<Map<String, String>> messages = new ArrayList<>();
        for (AiChatRequest.AiChatMessage message : request.messages()) {
            messages.add(Map.of("role", "assistant".equals(message.role()) ? "assistant" : "user",
                    "content", message.content() == null ? "" : message.content()));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.model());
        body.put("messages", messages);
        if (request.system() != null && !request.system().isBlank()) body.put("preamble", request.system());
        body.put("temperature", request.temperature());
        body.put("max_tokens", request.maxTokens());

        JsonNode root = AiHttpSupport.postJson(baseUrl() + "/v1/chat", headers(credentials), body);
        StringBuilder text = new StringBuilder();
        for (JsonNode part : root.path("message").path("content")) {
            if (part.has("text")) text.append(part.path("text").asText());
        }
        if (text.toString().isBlank()) {
            throw new AiProviderException(AiProviderException.Kind.UNKNOWN, "Cohere returned no content");
        }
        JsonNode usage = root.path("usage").path("tokens");
        return new AiChatResponse(text.toString().trim(), request.model(),
                usage.path("input_tokens").isNumber() ? usage.path("input_tokens").asInt() : null,
                usage.path("output_tokens").isNumber() ? usage.path("output_tokens").asInt() : null);
    }
}
