package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PersonalProfileIntegrationTest extends IntegrationTestSupport {

    @Test
    void profileIsCreatedUpdatedAndOwnerScoped() throws Exception {
        TestUser user = register("profile");

        JsonNode initial = getJson("/api/v1/profile", user);
        assertThat(initial.path("country").asText()).isEqualTo("Bangladesh");
        assertThat(initial.path("prayerCity").asText()).isEqualTo("Rangpur");

        JsonNode updated = putJson("/api/v1/profile", user, """
                {"preferredName":"Hredoy","city":"Rangpur","bloodGroup":"O+",
                 "institution":"Rangpur Polytechnic Institute","department":"CST","semester":"3rd Semester",
                 "careerGoal":"Junior DevOps Engineer","targetGpa":4.00,
                 "wakeBeforeFajrMinutes":30,"prayerRemindersEnabled":true}
                """);
        assertThat(updated.path("preferredName").asText()).isEqualTo("Hredoy");
        assertThat(updated.path("bloodGroup").asText()).isEqualTo("O+");
        assertThat(updated.path("targetGpa").asDouble()).isEqualTo(4.0);
        assertThat(updated.path("prayerRemindersEnabled").asBoolean()).isTrue();

        JsonNode fetched = getJson("/api/v1/profile", user);
        assertThat(fetched.path("institution").asText()).isEqualTo("Rangpur Polytechnic Institute");
        assertThat(fetched.path("city").asText()).isEqualTo("Rangpur");

        // A second user gets their own empty profile, never the first user's data.
        TestUser other = register("profile-other");
        JsonNode otherProfile = getJson("/api/v1/profile", other);
        assertThat(otherProfile.path("preferredName").isNull()).isTrue();
        assertThat(otherProfile.path("institution").isNull()).isTrue();

        // Oversized values are rejected.
        mockMvc.perform(web(put("/api/v1/profile"), user).contentType(APPLICATION_JSON)
                        .content("{\"preferredName\":\"" + "x".repeat(81) + "\"}"))
                .andExpect(status().isBadRequest());

        // Unauthenticated access is rejected.
        mockMvc.perform(put("/api/v1/profile").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
