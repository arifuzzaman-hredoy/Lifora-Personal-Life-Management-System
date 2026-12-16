package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthSecurityIntegrationTest extends IntegrationTestSupport {

    @Test
    void registerLoginLogoutFlow_andSeededDefaults() throws Exception {
        String email = uniqueEmail("auth");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", email);
        body.put("password", "Str0ngPass!2026");
        body.put("fullName", "Arif Test");
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(cookie().exists("LIFORA_SESSION"))
                .andExpect(cookie().httpOnly("LIFORA_SESSION", true))
                .andReturn();
        Cookie cookie = result.getResponse().getCookie("LIFORA_SESSION");
        assertThat(cookie).isNotNull();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(json.path("token").isNull()).isTrue();
        assertThat(json.path("preferences").path("interfaceLanguage").asText()).isEqualTo("en");
        assertThat(json.path("preferences").path("timezone").asText()).isEqualTo("Asia/Dhaka");
        assertThat(json.path("preferences").path("dashboardWidgets").size()).isGreaterThan(0);

        // Duplicate registration is rejected
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isConflict());

        // Wrong password
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", "WrongPass!123"))))
                .andExpect(status().isUnauthorized());

        // Correct login (case-insensitive email)
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email.toUpperCase(), "password", "Str0ngPass!2026"))))
                .andExpect(status().isOk()).andExpect(cookie().exists("LIFORA_SESSION"));

        // Me
        mockMvc.perform(get("/api/v1/me").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.user.fullName").value("Arif Test"));

        // Seeded automation rules & personal care
        JsonNode rules = getJson("/api/v1/automations", new TestUser(email, "Str0ngPass!2026", cookie, null, 0));
        assertThat(rules.size()).isEqualTo(11);
        JsonNode care = getJson("/api/v1/personal-care/today", new TestUser(email, "Str0ngPass!2026", cookie, null, 0));
        assertThat(care.size()).isGreaterThan(0);

        // Logout clears cookie
        mockMvc.perform(post("/api/v1/auth/logout").cookie(cookie).header("X-Requested-With", "lifora-web"))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("LIFORA_SESSION", 0));
    }

    @Test
    void validationErrors_areReportedPerField() throws Exception {
        Map<String, Object> body = Map.of("email", "not-an-email", "password", "short", "fullName", "");
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists())
                .andExpect(jsonPath("$.fieldErrors.fullName").exists());
    }

    @Test
    void unauthenticatedRequests_areRejected_andPublicDocsWork() throws Exception {
        mockMvc.perform(get("/api/v1/tasks")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/dashboard")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    @Test
    void csrfHeaderRequiredForCookieWrites_butNotForBearerDesktop() throws Exception {
        TestUser user = register("csrf");
        String taskJson = "{\"title\":\"CSRF guarded task\"}";

        // Cookie-auth POST without X-Requested-With is blocked
        mockMvc.perform(post("/api/v1/tasks").cookie(user.cookie()).contentType(MediaType.APPLICATION_JSON).content(taskJson))
                .andExpect(status().isForbidden());

        // With header it succeeds
        mockMvc.perform(web(post("/api/v1/tasks"), user).contentType(MediaType.APPLICATION_JSON).content(taskJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("CSRF guarded task"));

        // Desktop bearer auth works without the CSRF header
        TestUser desktopUser = registerDesktop("desktop");
        assertThat(desktopUser.token()).isNotBlank();
        mockMvc.perform(post("/api/v1/tasks").header("Authorization", "Bearer " + desktopUser.token())
                        .contentType(MediaType.APPLICATION_JSON).content(taskJson))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + desktopUser.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.fullName").value("Desktop Owner"));

        // Garbage bearer token is treated as anonymous
        mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
    }
}
