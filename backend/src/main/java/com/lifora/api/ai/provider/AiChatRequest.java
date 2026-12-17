package com.lifora.api.ai.provider;

import java.util.List;

/** A provider-neutral chat request. The conversation history is passed whole so switching keeps context. */
public record AiChatRequest(
        String model,
        List<AiChatMessage> messages,
        String system,
        boolean requireTools,
        boolean requireMultimodal,
        int maxTokens,
        double temperature) {

    public record AiChatMessage(String role, String content) {}
}
