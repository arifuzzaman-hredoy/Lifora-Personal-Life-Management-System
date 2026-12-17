package com.lifora.api;

import com.lifora.api.ai.AiMemory;
import com.lifora.api.ai.AiMemoryRepository;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verification of memory metadata edge cases that must never be invented or silently overwritten.
 * Read/write happens only in the isolated H2 test database.
 */
class MemoryIntelligenceVerificationTest extends IntegrationTestSupport {

    @Autowired AiMemoryRepository memoryRepository;
    @Autowired EntityManagerFactory entityManagerFactory;

    private AiMemory memory(TestUser user, String content, String source) {
        AiMemory memory = new AiMemory();
        memory.setUserId(user.id());
        memory.setContent(content);
        memory.setCategory("GENERAL");
        memory.setSource(source);
        memory.setConfirmed(true);
        return memoryRepository.save(memory);
    }

    private String chatText(TestUser user, String content) throws Exception {
        return postJson("/api/v1/ai/chat", user, objectMapper.writeValueAsString(java.util.Map.of("content", content)))
                .path("assistantMessage").path("content").asText();
    }

    private void setUpdatedAt(Long memoryId, java.time.Instant updatedAt) {
        var em = entityManagerFactory.createEntityManager();
        try {
            em.getTransaction().begin();
            em.createQuery("update AiMemory m set m.updatedAt = :at, m.lastConfirmedAt = null where m.id = :id")
                    .setParameter("at", updatedAt).setParameter("id", memoryId).executeUpdate();
            em.getTransaction().commit();
        } finally {
            em.close();
        }
    }

    @Test
    void missingSourceAndMissingTimestampStayUnknown() throws Exception {
        TestUser user = register("verify-memory-meta");
        AiMemory noSource = memory(user, "Fact without a source", null);
        AiMemory old = memory(user, "Fact with a stale timestamp", "USER");
        setUpdatedAt(old.getId(), java.time.Instant.now().minus(400, java.time.temporal.ChronoUnit.DAYS));

        String text = chatText(user, "Memory accuracy audit");
        assertThat(text).contains("| " + noSource.getId() + " |");
        assertThat(text).contains("| " + old.getId() + " |");
        // Source column for the first memory and validity for the old one.
        String firstRow = text.lines().filter(l -> l.contains("| " + noSource.getId() + " |")).findFirst().orElse("");
        assertThat(firstRow).contains("UNKNOWN");
        String oldRow = text.lines().filter(l -> l.contains("| " + old.getId() + " |")).findFirst().orElse("");
        assertThat(oldRow).contains("OUTDATED");
    }

    @Test
    void historicalContentIsNotPromotedToCurrent() throws Exception {
        TestUser user = register("verify-memory-history");
        memory(user, "Previously lived in Dhaka", "USER");
        String text = chatText(user, "Memory audit");
        assertThat(text).contains("HISTORICAL");
    }

    @Test
    void moreMemoriesThanRequestedAreNeverFabricated() throws Exception {
        TestUser user = register("verify-memory-limit");
        memory(user, "One", "USER");
        memory(user, "Two", "USER");
        memory(user, "Three", "USER");
        String text = chatText(user, "Show 5 memories from my memory");
        assertThat(text).contains("You asked for up to 5 memories", "Showing **3**");
    }

    @Test
    void historicalAndOutdatedPrecedenceUsesRealEvidence() throws Exception {
        TestUser user = register("verify-memory-precedence");
        AiMemory historical = memory(user, "Previously lived in Dhaka", "USER");
        AiMemory stale = memory(user, "Project idea for later", "USER");
        AiMemory fresh = memory(user, "Old meeting note", "USER");
        java.time.Instant longAgo = java.time.Instant.now().minus(400, java.time.temporal.ChronoUnit.DAYS);
        setUpdatedAt(historical.getId(), longAgo);
        setUpdatedAt(stale.getId(), longAgo);

        String text = chatText(user, "Memory accuracy audit");
        String historicalRow = text.lines().filter(l -> l.contains("Previously lived in Dhaka")).findFirst().orElse("");
        String staleRow = text.lines().filter(l -> l.contains("Project idea for later")).findFirst().orElse("");
        String freshRow = text.lines().filter(l -> l.contains("Old meeting note")).findFirst().orElse("");
        // Historical content keeps HISTORICAL even when stale; it is never reclassified as OUTDATED.
        assertThat(historicalRow).contains("HISTORICAL").doesNotContain("OUTDATED");
        // Missing confirmation + 400 days of age is OUTDATED.
        assertThat(staleRow).contains("OUTDATED");
        // The word "old" alone does not make a memory historical.
        assertThat(freshRow).contains("CURRENT").doesNotContain("HISTORICAL");
    }

    @Test
    void conflictingMemoriesRemainTraceableAndAreNotOverwritten() throws Exception {
        TestUser user = register("verify-memory-conflict");
        AiMemory first = memory(user, "City: Dhaka", "USER");
        AiMemory second = memory(user, "City: Rangpur", "USER");
        String text = chatText(user, "Contradiction detection");
        assertThat(text).contains("Dhaka").contains("Rangpur").contains("#" + first.getId()).contains("#" + second.getId());
        assertThat(memoryRepository.findByUserId(user.id()).size()).isEqualTo(2);
        assertThat(memoryRepository.findByIdAndUserId(first.getId(), user.id()).orElseThrow().getContent()).isEqualTo("City: Dhaka");
        assertThat(memoryRepository.findByIdAndUserId(second.getId(), user.id()).orElseThrow().getContent()).isEqualTo("City: Rangpur");
    }
}
