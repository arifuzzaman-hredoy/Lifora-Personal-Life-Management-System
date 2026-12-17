package com.lifora.api.ai;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Centralized sensitive-data filtering layer for everything sent to an external AI provider.
 *
 * It removes credentials (always), personal identifiers and the categories that must not leave
 * the server by default: date of birth, blood group, health metrics, height/weight, family
 * information, financial details and addresses/location. Local workflows are not filtered -
 * the owner keeps full access to their own data in the app.
 */
@Component
public class SensitiveDataFilter {
    public static final String REDACTED = "[redacted]";

    /** Credentials are never allowed to leave the server, in any form. */
    private static final List<Pattern> CREDENTIALS = List.of(
            Pattern.compile("(?i)\\b(password|passwd|pwd|api[ _-]?key|apikey|secret|client secret|token|authorization|bearer)\\b\\s*[:=]?\\s*[^\\s;,]+"),
            Pattern.compile("\\b(sk-[A-Za-z0-9_-]{8,}|gsk_[A-Za-z0-9_-]{8,}|AIza[0-9A-Za-z_-]{20,}|AQ\\.[A-Za-z0-9_-]{10,}|cfut_[A-Za-z0-9_-]{8,}|cohere_[A-Za-z0-9_-]{8,}|gh[pousr]_[A-Za-z0-9]{20,}|xox[baprs]-[A-Za-z0-9-]{10,})\\b"),
            Pattern.compile("\\beyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\b"));

    /** Personal identifiers and the categories excluded from external prompts by default. */
    private static final List<Pattern> PERSONAL = List.of(
            Pattern.compile("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b"),
            Pattern.compile("(?<!\\d)\\d{9,}(?!\\d)"),
            Pattern.compile("(?<!\\d)(?:\\+?\\d{1,3}[\\s-]?)?(?:\\d[\\s-]?){9,14}\\d(?!\\d)"),
            Pattern.compile("(?i)\\b(date of birth|dob|born)\\b[^;\\n]*"),
            Pattern.compile("(?i)\\bblood group\\b[^;\\n]*"),
            Pattern.compile("(?i)\\b(height|weight|target weight|fitness goal)\\b[^;\\n]*"),
            Pattern.compile("(?i)\\b(family notes|family|father|mother|sibling|emergency contact)\\b[^;\\n]*"),
            Pattern.compile("(?i)\\b(financial notes|finances|monthly budget|savings rate|income|expense|net worth)\\b[^;\\n]*"),
            Pattern.compile("(?i)\\b(present address|permanent address|address|lives in)\\b[^;\\n]*"),
            Pattern.compile("(?i)\\b\\d+(\\.\\d+)?\\s*(kg|cm)\\b"),
            Pattern.compile("(?i)\\b(BDT|USD|EUR|GBP|INR|৳|\\$)\\s?\\d[\\d,.]*"));

    /** True when the text still contains something this filter would redact (used by tests). */
    public boolean containsSensitive(String text) {
        return text != null && (!redact(text, CREDENTIALS).equals(text) || !redact(text, PERSONAL).equals(text));
    }

    /** Returns the text with credentials and sensitive personal values replaced. */
    public String filter(String text) {
        if (text == null || text.isBlank()) return text;
        String filtered = redact(text, CREDENTIALS);
        filtered = redact(filtered, PERSONAL);
        return filtered;
    }

    /** Lists which categories were removed, without returning the removed values. */
    public List<String> categories(String text) {
        List<String> found = new ArrayList<>();
        if (text == null) return found;
        if (!redact(text, CREDENTIALS).equals(text)) found.add("CREDENTIALS");
        if (!redact(text, PERSONAL).equals(text)) found.add("PERSONAL_DATA");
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
