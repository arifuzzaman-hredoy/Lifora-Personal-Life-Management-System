package com.lifora.api.ai.provider;

/**
 * A model offered by a provider. {@code free} is deliberately nullable: null means unknown and
 * such a model is never activated in free-only mode.
 */
public record AiModelInfo(
        String id,
        String name,
        Long contextWindow,
        boolean supportsTools,
        boolean supportsReasoning,
        boolean multimodal,
        Boolean free,
        String freeNote) {}
