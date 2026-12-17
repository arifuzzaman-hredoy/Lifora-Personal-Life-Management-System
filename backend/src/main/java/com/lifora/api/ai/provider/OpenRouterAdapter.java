package com.lifora.api.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class OpenRouterAdapter extends OpenAiCompatibleAdapter {

    @Override
    public AiProviderDefinition definition() {
        return new AiProviderDefinition(
                "openrouter", "OpenRouter",
                "One API for hundreds of models, including many free ones (openrouter/free and :free variants).",
                "https://openrouter.ai", "https://openrouter.ai/keys", "https://openrouter.ai/docs",
                "https://openrouter.ai/api/v1", "Bearer API key", "OpenAI-compatible Chat Completions",
                "Models with zero input and output pricing are free; paid models require credits and are never used by LIFORA.",
                true, true, AiProviderDefinition.noFields());
    }

    @Override
    protected Map<String, String> headers(AiProviderCredentials credentials) {
        Map<String, String> headers = super.headers(credentials);
        headers.put("HTTP-Referer", "https://lifora.oxytumzone.com");
        headers.put("X-Title", "LIFORA");
        return headers;
    }

    @Override
    protected AiModelInfo toModel(String id, JsonNode raw) {
        JsonNode pricing = raw.path("pricing");
        Boolean free = null;
        String note = null;
        if (pricing.isObject() && pricing.has("prompt") && pricing.has("completion")) {
            boolean zeroPrompt = isZero(pricing.path("prompt"));
            boolean zeroCompletion = isZero(pricing.path("completion"));
            if (zeroPrompt && zeroCompletion) {
                free = true;
                note = "OpenRouter reports zero input and output pricing";
            } else {
                free = false;
                note = "Paid model according to OpenRouter pricing";
            }
        } else {
            note = "Pricing not reported by OpenRouter - not usable in free-only mode";
        }
        // The free router does not guarantee which underlying models it selects, so it can never
        // be treated as verified free, whatever its own price field says.
        if ("openrouter/free".equals(id)) {
            free = null;
            note = "Router routing cannot be verified as zero-cost - not usable in free-only mode";
        }
        JsonNode architecture = raw.path("architecture");
        boolean multimodal = false;
        for (JsonNode modality : architecture.path("input_modalities")) {
            if ("image".equalsIgnoreCase(modality.asText())) multimodal = true;
        }
        boolean tools = false;
        boolean reasoning = false;
        for (JsonNode parameter : raw.path("supported_parameters")) {
            if ("tools".equalsIgnoreCase(parameter.asText())) tools = true;
            if ("reasoning".equalsIgnoreCase(parameter.asText())) reasoning = true;
        }
        String name = raw.path("name").asText(id);
        Long context = raw.path("context_length").isNumber() ? raw.path("context_length").asLong() : null;
        return new AiModelInfo(id, name, context, tools, reasoning, multimodal, free, note);
    }

    private boolean isZero(JsonNode price) {
        if (price.isMissingNode() || price.isNull()) return false;
        try {
            return Double.parseDouble(price.asText("1")) == 0.0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    @Override
    public List<AiModelInfo> discoverModels(AiProviderCredentials credentials) {
        return new ArrayList<>(super.discoverModels(credentials));
    }
}
