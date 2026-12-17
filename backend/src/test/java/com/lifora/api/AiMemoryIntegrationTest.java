package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifora.api.ai.AiMemoryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AiMemoryIntegrationTest extends IntegrationTestSupport {

    @Autowired AiMemoryRepository memoryRepository;

    @Test
    void memoriesAreDeduplicatedMergedEditedAndDeleted() throws Exception {
        TestUser user = register("memory-dedupe");
        JsonNode first = postJson("/api/v1/ai/memories", user,
                "{\"content\":\"  Likes   morning workouts \",\"category\":\"PREFERENCE\",\"importance\":2}");
        JsonNode second = postJson("/api/v1/ai/memories", user,
                "{\"content\":\"likes morning workouts\",\"category\":\"HEALTH\",\"importance\":4}");
        assertThat(second.path("id").asLong()).isEqualTo(first.path("id").asLong());
        assertThat(getJson("/api/v1/ai/memories", user).size()).isEqualTo(1);
        assertThat(second.path("importance").asInt()).isEqualTo(4);
        assertThat(second.path("category").asText()).isEqualTo("HEALTH");
        assertThat(second.path("content").asText()).isEqualTo("Likes morning workouts");

        // Edit keeps the same record and updates the managed fields.
        JsonNode updated = objectMapper.readTree(mockMvc.perform(web(put("/api/v1/ai/memories/" + first.path("id").asLong()), user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Prefers evening study\",\"category\":\"STUDY\",\"importance\":5,\"confirmed\":true}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(updated.path("content").asText()).isEqualTo("Prefers evening study");
        assertThat(updated.path("importance").asInt()).isEqualTo(5);

        mockMvc.perform(web(delete("/api/v1/ai/memories/" + first.path("id").asLong()), user)).andExpect(status().isNoContent());
        assertThat(getJson("/api/v1/ai/memories", user).size()).isZero();
    }

    @Test
    void memoriesAreIsolatedBetweenAccounts() throws Exception {
        TestUser alice = register("memory-alice");
        TestUser bob = register("memory-bob");
        JsonNode memory = postJson("/api/v1/ai/memories", alice, "{\"content\":\"Alice private fact\"}");

        assertThat(getJson("/api/v1/ai/memories", bob).size()).isZero();
        mockMvc.perform(web(get("/api/v1/ai/memories/" + memory.path("id").asLong()), bob)).andExpect(status().isNotFound());
        mockMvc.perform(web(put("/api/v1/ai/memories/" + memory.path("id").asLong()), bob)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"hijacked\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(web(delete("/api/v1/ai/memories/" + memory.path("id").asLong()), bob)).andExpect(status().isNotFound());
        assertThat(memoryRepository.findByIdAndUserId(memory.path("id").asLong(), alice.id())).isPresent();
    }

    @Test
    void importanceRanksMemoriesForRetrieval() throws Exception {
        TestUser user = register("memory-ranking");
        postJson("/api/v1/ai/memories", user, "{\"content\":\"Low priority note\",\"importance\":1}");
        postJson("/api/v1/ai/memories", user, "{\"content\":\"Critical preference\",\"importance\":5}");
        JsonNode list = getJson("/api/v1/ai/memories", user);
        assertThat(list.get(0).path("content").asText()).isEqualTo("Critical preference");
    }
}
