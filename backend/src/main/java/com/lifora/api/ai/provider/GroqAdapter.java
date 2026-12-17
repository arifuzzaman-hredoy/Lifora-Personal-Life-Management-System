package com.lifora.api.ai.provider;

import org.springframework.stereotype.Component;

@Component
public class GroqAdapter extends OpenAiCompatibleAdapter {
    @Override
    public AiProviderDefinition definition() {
        return new AiProviderDefinition(
                "groq", "Groq",
                "Very fast inference on open models (Llama, Qwen, GPT-OSS) with an OpenAI-compatible API.",
                "https://groq.com", "https://console.groq.com/keys", "https://console.groq.com/docs",
                "https://api.groq.com/openai/v1", "Bearer API key", "OpenAI-compatible Chat Completions",
                "Free tier with per-minute and per-day rate limits on the developer plan.",
                true, true, AiProviderDefinition.noFields());
    }
}
