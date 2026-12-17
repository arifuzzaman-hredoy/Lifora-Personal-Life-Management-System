package com.lifora.api.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Shared implementation for providers that expose the OpenAI Chat Completions protocol. */
abstract class OpenAiCompatibleAdapter implements AiProviderAdapter {

    protected String baseUrl(AiProviderCredentials credentials) {
        return definition().apiEndpoint();
    }

    protected Map<String, String> headers(AiProviderCredentials credentials) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + credentials.apiKey());
        headers.put("Content-Type", "application/json");
        headers.put("User-Agent", "LIFORA/1.0");
        return headers;
    }

    @Override
    public List<AiModelInfo> discoverModels(AiProviderCredentials credentials) {
        JsonNode root = AiHttpSupport.getJson(baseUrl(credentials) + "/models", headers(credentials));
        List<AiModelInfo> models = new ArrayList<>();
        for (JsonNode raw : root.path("data")) {
            String id = raw.path("id").asText("");
            if (!id.isBlank()) models.add(toModel(id, raw));
        }
        return models;
    }

    protected AiModelInfo toModel(String id, JsonNode raw) {
        return new AiModelInfo(id, id, null, looksLikeToolModel(id), looksLikeReasoningModel(id), looksLikeMultimodal(id), null, null);
    }

    @Override
    public void testConnection(AiProviderCredentials credentials) {
        discoverModels(credentials);
    }

    @Override
    public AiChatResponse chat(AiProviderCredentials credentials, AiChatRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.model());
        List<Map<String, String>> messages = new ArrayList<>();
        if (request.system() != null && !request.system().isBlank()) {
            messages.add(Map.of("role", "system", "content", request.system()));
        }
        for (AiChatRequest.AiChatMessage message : request.messages()) {
            messages.add(Map.of("role", message.role(), "content", message.content() == null ? "" : message.content()));
        }
        body.put("messages", messages);
        body.put("temperature", request.temperature());
        body.put("max_tokens", request.maxTokens());

        JsonNode root = AiHttpSupport.postJson(baseUrl(credentials) + "/chat/completions", headers(credentials), body);
        JsonNode choice = root.path("choices").path(0);
        String text = choice.path("message").path("content").asText(null);
        if (text == null) text = choice.path("text").asText(null);
        if (text == null || text.isBlank()) {
            throw new AiProviderException(AiProviderException.Kind.UNKNOWN, "Provider returned no content");
        }
        if ("length".equalsIgnoreCase(choice.path("finish_reason").asText(""))) {
            text = text + "\n\n> [!WARNING]\n> The provider stopped at its output limit, so this answer may be incomplete. Ask for the next part to continue.";
        }
        JsonNode usage = root.path("usage");
        return new AiChatResponse(
                text.trim(),
                root.path("model").asText(request.model()),
                usage.path("prompt_tokens").isNumber() ? usage.path("prompt_tokens").asInt() : null,
                usage.path("completion_tokens").isNumber() ? usage.path("completion_tokens").asInt() : null);
    }

    protected static boolean looksLikeToolModel(String id) {
        String lower = id.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("llama-3") || lower.contains("llama-4") || lower.contains("qwen")
                || lower.contains("gpt-oss") || lower.contains("mistral") || lower.contains("command")
                || lower.contains("deepseek") || lower.contains("gemini") || lower.contains("gpt-4");
    }

    protected static boolean looksLikeReasoningModel(String id) {
        String lower = id.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("reason") || lower.contains("thinking") || lower.contains("deepseek-r")
                || lower.contains("qwq") || lower.contains("o1") || lower.contains("o3") || lower.contains("r1");
    }

    protected static boolean looksLikeMultimodal(String id) {
        String lower = id.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("vision") || lower.contains("vl") || lower.contains("gemini")
                || lower.contains("llava") || lower.contains("pixtral") || lower.contains("multimodal");
    }
}
