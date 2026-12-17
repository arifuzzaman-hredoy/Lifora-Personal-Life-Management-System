package com.lifora.api.ai.provider;

import com.lifora.api.config.LiforaProperties;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

/**
 * Curated catalog of models that are known to be usable on a provider's free tier.
 *
 * It is an allowlist, not a live price feed: a model that is not listed stays "unknown" and can
 * never be activated or used. Entries carry the date they were last reviewed against the
 * provider's free-tier documentation and expire after {@code lifora.ai.free-catalog-ttl-days}
 * so stale claims are never trusted. Provider billing changes are outside LIFORA's control.
 */
@Component
public class AiModelCatalog {
    public record VerifiedModel(String provider, String pattern, boolean free, String note, String verifiedOn) {}

    public static final String CATALOG_REVIEWED_ON = "2026-12-17";

    private static final List<VerifiedModel> VERIFIED = List.of(
            // Google Gemini free tier (AI Studio) - chat models.
            new VerifiedModel("gemini", "gemini-2.5-flash*", true, "Gemini API free tier", CATALOG_REVIEWED_ON),
            new VerifiedModel("gemini", "gemini-2.5-pro*", true, "Gemini API free tier (lower limits)", CATALOG_REVIEWED_ON),
            new VerifiedModel("gemini", "gemini-2.0-flash*", true, "Gemini API free tier", CATALOG_REVIEWED_ON),
            new VerifiedModel("gemini", "gemini-1.5-flash*", true, "Gemini API free tier", CATALOG_REVIEWED_ON),
            new VerifiedModel("gemini", "gemini-1.5-pro*", true, "Gemini API free tier (lower limits)", CATALOG_REVIEWED_ON),
            // Groq free developer tier.
            new VerifiedModel("groq", "llama-3.3-70b-versatile", true, "Groq free tier", CATALOG_REVIEWED_ON),
            new VerifiedModel("groq", "llama-3.1-8b-instant", true, "Groq free tier", CATALOG_REVIEWED_ON),
            new VerifiedModel("groq", "llama-4*", true, "Groq free tier", CATALOG_REVIEWED_ON),
            new VerifiedModel("groq", "qwen*", true, "Groq free tier", CATALOG_REVIEWED_ON),
            new VerifiedModel("groq", "openai/gpt-oss*", true, "Groq free tier", CATALOG_REVIEWED_ON),
            new VerifiedModel("groq", "deepseek-r1*", true, "Groq free tier", CATALOG_REVIEWED_ON),
            new VerifiedModel("groq", "gemma2*", true, "Groq free tier", CATALOG_REVIEWED_ON),
            new VerifiedModel("groq", "mixtral*", true, "Groq free tier", CATALOG_REVIEWED_ON),
            // NVIDIA NIM developer credits.
            new VerifiedModel("nvidia", "meta/llama-3.1*", true, "NVIDIA NIM free developer credits", CATALOG_REVIEWED_ON),
            new VerifiedModel("nvidia", "nvidia/llama*", true, "NVIDIA NIM free developer credits", CATALOG_REVIEWED_ON),
            new VerifiedModel("nvidia", "mistralai/*", true, "NVIDIA NIM free developer credits", CATALOG_REVIEWED_ON),
            new VerifiedModel("nvidia", "deepseek-ai/*", true, "NVIDIA NIM free developer credits", CATALOG_REVIEWED_ON),
            new VerifiedModel("nvidia", "qwen/*", true, "NVIDIA NIM free developer credits", CATALOG_REVIEWED_ON),
            // Cloudflare Workers AI free daily Neurons allocation.
            new VerifiedModel("cloudflare", "@cf/meta/llama*", true, "Cloudflare free daily allocation", CATALOG_REVIEWED_ON),
            new VerifiedModel("cloudflare", "@cf/qwen*", true, "Cloudflare free daily allocation", CATALOG_REVIEWED_ON),
            new VerifiedModel("cloudflare", "@cf/mistral*", true, "Cloudflare free daily allocation", CATALOG_REVIEWED_ON),
            new VerifiedModel("cloudflare", "@cf/google/gemma*", true, "Cloudflare free daily allocation", CATALOG_REVIEWED_ON),
            // Cohere trial keys.
            new VerifiedModel("cohere", "command-r*", true, "Cohere trial key", CATALOG_REVIEWED_ON),
            new VerifiedModel("cohere", "command-a*", true, "Cohere trial key", CATALOG_REVIEWED_ON));

    private final int ttlDays;

    public AiModelCatalog(LiforaProperties properties) {
        this.ttlDays = Math.max(1, properties.getAi().getFreeCatalogTtlDays());
    }

    /** Applies the catalog to a discovered model. Dynamic provider pricing always wins. */
    public AiModelInfo apply(String provider, AiModelInfo model) {
        return apply(provider, model, LocalDate.now());
    }

    AiModelInfo apply(String provider, AiModelInfo model, LocalDate today) {
        if (model.free() != null) return model;
        String id = model.id() == null ? "" : model.id().toLowerCase(Locale.ROOT);
        for (VerifiedModel entry : VERIFIED) {
            if (!entry.provider().equals(provider)) continue;
            if (!matches(entry.pattern().toLowerCase(Locale.ROOT), id)) continue;
            LocalDate verified = LocalDate.parse(entry.verifiedOn());
            if (ChronoUnit.DAYS.between(verified, today) > ttlDays) {
                return new AiModelInfo(model.id(), model.name(), model.contextWindow(), model.supportsTools(),
                        model.supportsReasoning(), model.multimodal(), null,
                        "Catalog verification expired on " + entry.verifiedOn() + " - re-verify before use");
            }
            return new AiModelInfo(model.id(), model.name(), model.contextWindow(), model.supportsTools(),
                    model.supportsReasoning(), model.multimodal(), entry.free(),
                    entry.note() + " · catalog " + entry.verifiedOn());
        }
        return model;
    }

    public List<VerifiedModel> entries() {
        return VERIFIED;
    }

    static boolean matches(String pattern, String value) {
        if (pattern.endsWith("*")) return value.startsWith(pattern.substring(0, pattern.length() - 1));
        return pattern.equals(value);
    }
}
