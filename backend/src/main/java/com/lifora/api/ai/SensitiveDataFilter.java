package com.lifora.api.ai;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Last line of defence before text leaves the server for an external AI provider.
 *
 * Credentials are always removed, whatever the user's settings are: passwords, API keys,
 * bearer tokens, JWTs and provider key shapes are never sent to a third-party model. Personal
 * context (profile, memories, health, finance, family) is intentionally passed through - the
 * owner asked for their assistant to have their full information, and local workflows always
 * had access to it. The app's own authorization rules still decide who may read what.
 */
@Component
public class SensitiveDataFilter {
    public static final String REDACTED = "[redacted]";

    /** Credentials are never allowed to leave the server, in any form. */
    private static final List<Pattern> CREDENTIALS = List.of(
            Pattern.compile("(?i)\\b(password|passwd|pwd|api[ _-]?key|apikey|secret|client secret|token|authorization|bearer)\\b\\s*[:=]?\\s*[^\\s;,]+"),
            Pattern.compile("\\b(sk-[A-Za-z0-9_-]{8,}|gsk_[A-Za-z0-9_-]{8,}|AIza[0-9A-Za-z_-]{20,}|AQ\\.[A-Za-z0-9_-]{10,}|cfut_[A-Za-z0-9_-]{8,}|cohere_[A-Za-z0-9_-]{8,}|gh[pousr]_[A-Za-z0-9]{20,}|xox[baprs]-[A-Za-z0-9-]{10,})\\b"),
            Pattern.compile("\\beyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\b"));

    /** True when the text still contains a credential this filter would redact (used by tests). */
    public boolean containsSensitive(String text) {
        return text != null && !redact(text, CREDENTIALS).equals(text);
    }

    /** Returns the text with credentials replaced; personal context is preserved. */
    public String filter(String text) {
        if (text == null || text.isBlank()) return text;
        return redact(text, CREDENTIALS);
    }

    /** Lists which categories were removed, without returning the removed values. */
    public List<String> categories(String text) {
        List<String> found = new ArrayList<>();
        if (text != null && !redact(text, CREDENTIALS).equals(text)) found.add("CREDENTIALS");
        return found;
    }

    private String redact(String text, List<Pattern> patterns) {
        String out = text;
        for (Pattern pattern : patterns) {
            out = pattern.matcher(out).replaceAll(REDACTED);
        }
        return out;
    }
}
