package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AiToolConfirmationIntegrationTest extends IntegrationTestSupport {

    private JsonNode chat(TestUser user, String content) throws Exception {
        return postJson("/api/v1/ai/chat", user, "{\"content\":\"" + content.replace("\"", "\\\"") + "\"}");
    }

    @Test
    void deleteRequiresConfirmationAndIsOwnerScoped() throws Exception {
        TestUser user = register("ai-tools");
        JsonNode task = postJson("/api/v1/tasks", user, "{\"title\":\"AI delete target\"}");
        long taskId = task.path("id").asLong();

        JsonNode reply = chat(user, "delete task " + taskId);
        assertThat(reply.path("assistantMessage").path("content").asText()).contains("needs your confirmation");

        JsonNode actions = getJson("/api/v1/ai/actions?status=PENDING", user);
        assertThat(actions.size()).isEqualTo(1);
        long actionId = actions.get(0).path("id").asLong();

        // Another user can neither see nor confirm it.
        TestUser other = register("ai-tools-other");
        assertThat(getJson("/api/v1/ai/actions?status=PENDING", other).size()).isZero();
        mockMvc.perform(web(post("/api/v1/ai/actions/" + actionId + "/confirm"), other))
                .andExpect(status().isNotFound());

        // Confirming executes the deletion.
        JsonNode confirmed = postJson("/api/v1/ai/actions/" + actionId + "/confirm", user, "");
        assertThat(confirmed.path("status").asText()).isEqualTo("CONFIRMED");
        mockMvc.perform(get("/api/v1/tasks/" + taskId).cookie(user.cookie()))
                .andExpect(status().isNotFound());

        // Replay is rejected.
        mockMvc.perform(web(post("/api/v1/ai/actions/" + actionId + "/confirm"), user))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cancellationKeepsTheRecordAndCompleteTaskRunsImmediately() throws Exception {
        TestUser user = register("ai-tools-cancel");
        JsonNode task = postJson("/api/v1/tasks", user, "{\"title\":\"Keep me\"}");
        long taskId = task.path("id").asLong();

        chat(user, "delete task " + taskId);
        long actionId = getJson("/api/v1/ai/actions?status=PENDING", user).get(0).path("id").asLong();
        postJson("/api/v1/ai/actions/" + actionId + "/cancel", user, "");
        mockMvc.perform(get("/api/v1/tasks/" + taskId).cookie(user.cookie())).andExpect(status().isOk());

        JsonNode done = chat(user, "complete task " + taskId);
        assertThat(done.path("assistantMessage").path("content").asText()).contains("marked as done");
        JsonNode updated = getJson("/api/v1/tasks/" + taskId, user);
        assertThat(updated.path("status").asText()).isEqualTo("DONE");
    }
}
