package com.lifora.api.ai.provider;

/** Normalized provider response. Text may be Markdown; token counts are null when not reported. */
public record AiChatResponse(String text, String model, Integer promptTokens, Integer completionTokens) {}
