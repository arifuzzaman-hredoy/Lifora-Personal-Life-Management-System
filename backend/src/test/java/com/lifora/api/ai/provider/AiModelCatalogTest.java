package com.lifora.api.ai.provider;

import com.lifora.api.config.LiforaProperties;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class AiModelCatalogTest {

    private AiModelCatalog catalog(int ttlDays) {
        LiforaProperties properties = new LiforaProperties();
        properties.getAi().setFreeCatalogTtlDays(ttlDays);
        return new AiModelCatalog(properties);
    }

    private AiModelInfo model(String id, Boolean free) {
        return new AiModelInfo(id, id, 1000L, true, false, false, free, null);
    }

    @Test
    void verifiedCatalogEntriesAreFreeWithinTheTtl() {
        AiModelCatalog catalog = catalog(45);
        LocalDate reviewed = LocalDate.parse(AiModelCatalog.CATALOG_REVIEWED_ON);
        AiModelInfo result = catalog.apply("gemini", model("gemini-2.5-flash", null), reviewed.plusDays(10));
        assertEquals(Boolean.TRUE, result.free());
        assertTrue(result.freeNote().contains("catalog"));
    }

    @Test
    void catalogEntriesExpire() {
        AiModelCatalog catalog = catalog(45);
        LocalDate reviewed = LocalDate.parse(AiModelCatalog.CATALOG_REVIEWED_ON);
        AiModelInfo result = catalog.apply("gemini", model("gemini-2.5-flash", null), reviewed.plusDays(46));
        assertNull(result.free(), "an expired verification must be treated as unknown");
        assertTrue(result.freeNote().contains("expired"));
    }

    @Test
    void dynamicPricingAlwaysWins() {
        AiModelCatalog catalog = catalog(45);
        AiModelInfo paid = catalog.apply("openrouter", model("anything", false));
        assertEquals(Boolean.FALSE, paid.free());
    }

    @Test
    void unlistedModelsStayUnknown() {
        AiModelCatalog catalog = catalog(45);
        assertNull(catalog.apply("gemini", model("not-a-known-model", null)).free());
        assertNull(catalog.apply("unknown-provider", model("gemini-2.5-flash", null)).free());
    }

    @Test
    void wildcardPatternsMatchPrefixes() {
        assertTrue(AiModelCatalog.matches("llama-4*", "llama-4-scout-17b"));
        assertFalse(AiModelCatalog.matches("llama-4*", "llama-3.3-70b"));
        assertTrue(AiModelCatalog.matches("exact-model", "exact-model"));
        assertFalse(AiModelCatalog.matches("exact-model", "exact-model-2"));
    }
}
