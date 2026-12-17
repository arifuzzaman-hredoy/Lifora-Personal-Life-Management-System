package com.lifora.api.ai.provider;

/** A classified provider failure. The message never contains API keys or request content. */
public class AiProviderException extends RuntimeException {
    public enum Kind { QUOTA, RATE_LIMIT, AUTH, UNAVAILABLE, MODEL_UNAVAILABLE, BAD_REQUEST, UNKNOWN }

    private final Kind kind;
    private final Integer retryAfterSeconds;

    public AiProviderException(Kind kind, String message) {
        this(kind, message, null);
    }

    public AiProviderException(Kind kind, String message, Integer retryAfterSeconds) {
        super(message);
        this.kind = kind;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public Kind getKind() {
        return kind;
    }

    public Integer getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
