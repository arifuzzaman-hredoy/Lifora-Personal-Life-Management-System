package com.lifora.api.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class GeminiAdapter implements AiProviderAdapter {
    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta";

    protected String baseUrl() { return BASE; }

    @Override
    public AiProviderDefinition definition() {
        return new AiProviderDefinition(
                "gemini", "Google Gemini",
                "Google's Gemini models through the official Generative Language API.",
                "https://ai.google.dev", "https://aistudio.google.com/apikey", "https://ai.google.dev/gemini-api/docs",
                BASE, "API key (x-goog-api-key header)", "Gemini REST (generateContent)",
                "Free tier with per-minute and per-day request limits in Google AI Studio.",
                true, true, AiProviderDefinition.noFields());
    }

    private Map<String, String> headers(AiProviderCredentials credentials) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("x-goog-api-key", credentials.apiKey());
        headers.put("Content-Type", "application/json");
        headers.put("User-Agent", "LIFORA/1.0");
        return headers;
    }

    @Override
    public List<AiModelInfo> discoverModels(AiProviderCredentials credentials) {
        JsonNode root = AiHttpSupport.getJson(baseUrl() + "/models?pageSize=200", headers(credentials));
        List<AiModelInfo> models = new ArrayList<>();
        for (JsonNode raw : root.path("models")) {
            String name = raw.path("name").asText("");
            if (name.startsWith("models/")) name = name.substring("models/".length());
            boolean generates = false;
            for (JsonNode method : raw.path("supportedGenerationMethods")) {
                if ("generateContent".equalsIgnoreCase(method.asText())) generates = true;
            }
            if (!generates || name.isBlank()) continue;
            Long context = raw.path("inputTokenLimit").isNumber() ? raw.path("inputTokenLimit").asLong() : null;
            String lower = name.toLowerCase(java.util.Locale.ROOT);
            models.add(new AiModelInfo(name, raw.path("displayName").asText(name), context,
                    true, lower.contains("thinking") || lower.contains("2.5-pro"), true, null, null));
        }
        return models;
    }

    @Override
    public void testConnection(AiProviderCredentials credentials) {
        discoverModels(credentials);
    }

    @Override
    public AiChatResponse chat(AiProviderCredentials credentials, AiChatRequest request) {
        String model = request.model();
        if (model.startsWith("models/")) model = model.substring("models/".length());

        List<Map<String, Object>> contents = new ArrayList<>();
        for (AiChatRequest.AiChatMessage message : request.messages()) {
            String role = "assistant".equals(message.role()) ? "model" : "user";
            contents.add(Map.of("role", role, "parts", List.of(Map.of("text", message.content() == null ? "" : message.content()))));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        if (request.system() != null && !request.system().isBlank()) {
            body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", request.system()))));
        }
        body.put("contents", contents);
        body.put("generationConfig", Map.of("temperature", request.temperature(), "maxOutputTokens", request.maxTokens()));

        JsonNode root = AiHttpSupport.postJson(baseUrl() + "/models/" + model + ":generateContent", headers(credentials), body);
        JsonNode candidate = root.path("candidates").path(0);
        StringBuilder text = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (part.has("text")) text.append(part.path("text").asText());
        }
        if (text.toString().isBlank()) {
            String reason = candidate.path("finishReason").asText("");
            throw new AiProviderException(AiProviderException.Kind.UNKNOWN, "Gemini returned no content" + (reason.isBlank() ? "" : " (" + reason + ")"));
        }
        String content = text.toString().trim();
        if ("MAX_TOKENS".equalsIgnoreCase(candidate.path("finishReason").asText(""))) {
            content = content + "\n\n> [!WARNING]\n> Gemini stopped at its output limit, so this answer may be incomplete. Ask for the next part to continue.";
        }
        JsonNode usage = root.path("usageMetadata");
        return new AiChatResponse(content, model,
                usage.path("promptTokenCount").isNumber() ? usage.path("promptTokenCount").asInt() : null,
                usage.path("candidatesTokenCount").isNumber() ? usage.path("candidatesTokenCount").asInt() : null);
    }
}
