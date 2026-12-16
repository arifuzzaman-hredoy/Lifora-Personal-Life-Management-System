package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AiMemoryIntegrationTest extends IntegrationTestSupport {

    @Test
    void memoriesAreCrudAndOwnerScoped() throws Exception {
        TestUser user = register("memory");
        assertThat(getJson("/api/v1/ai/memories", user).size()).isZero();

        JsonNode created = postJson("/api/v1/ai/memories", user,
                "{\"content\":\"Prefers morning workouts\",\"category\":\"PREFERENCE\",\"source\":\"USER\"}");
        long id = created.path("id").asLong();
        assertThat(created.path("content").asText()).isEqualTo("Prefers morning workouts");

        JsonNode updated = putJson("/api/v1/ai/memories/" + id, user,
                "{\"content\":\"Prefers morning workouts and 8h sleep\",\"category\":\"PREFERENCE\"}");
        assertThat(updated.path("content").asText()).contains("8h sleep");

        // Another user can neither list nor read the memory.
        TestUser other = register("memory-other");
        assertThat(getJson("/api/v1/ai/memories", other).size()).isZero();
        mockMvc.perform(get("/api/v1/ai/memories/" + id).cookie(other.cookie()))
                .andExpect(status().isNotFound());

        // The assistant's "remember" intent stores a memory...
        JsonNode chat = postJson("/api/v1/ai/chat", user, "{\"content\":\"Remember that I study best at night\"}");
        assertThat(chat.path("assistantMessage").path("content").asText()).contains("Remembered");
        assertThat(getJson("/api/v1/ai/memories", user).size()).isEqualTo(2);

        // ...without duplicating an identical statement.
        postJson("/api/v1/ai/chat", user, "{\"content\":\"Remember that I study best at night\"}");
        assertThat(getJson("/api/v1/ai/memories", user).size()).isEqualTo(2);

        mockMvc.perform(web(delete("/api/v1/ai/memories/" + id), user)).andExpect(status().isNoContent());
        assertThat(getJson("/api/v1/ai/memories", user).size()).isEqualTo(1);
    }
}
