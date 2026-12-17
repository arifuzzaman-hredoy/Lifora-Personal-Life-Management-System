package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTestSupport {
    @Autowired protected MockMvc mockMvc;
    @Autowired protected ObjectMapper objectMapper;

    protected record TestUser(String email, String password, Cookie cookie, String token, long id) {}

    private static final java.util.concurrent.atomic.AtomicInteger RATE_IP = new java.util.concurrent.atomic.AtomicInteger(1);

    /** Unique forwarded IP per registration so the production rate limiter does not trip across the test suite. */
    private static String nextTestIp() {
        int n = RATE_IP.getAndIncrement();
        return "10.20." + (n / 250) + "." + (n % 250 + 1);
    }

    protected String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@lifora.test";
    }

    protected TestUser register(String prefix) throws Exception {
        String email = uniqueEmail(prefix);
        String password = "Str0ngPass!2026";
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", email);
        body.put("password", password);
        body.put("fullName", "Test Owner");
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", nextTestIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie cookie = result.getResponse().getCookie("LIFORA_SESSION");
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        long id = json.path("user").path("id").asLong();
        return new TestUser(email, password, cookie, null, id);
    }

    protected TestUser registerDesktop(String prefix) throws Exception {
        String email = uniqueEmail(prefix);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", email);
        body.put("password", "Str0ngPass!2026");
        body.put("fullName", "Desktop Owner");
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Lifora-Client", "desktop")
                        .header("X-Forwarded-For", nextTestIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return new TestUser(email, "Str0ngPass!2026", null, json.path("token").asText(), json.path("user").path("id").asLong());
    }

    /** Stable per-account forwarded IP so AI rate limits (60/min per IP) never trip across the test suite. */
    private static String clientIp(TestUser user) {
        long id = Math.max(1, user.id());
        return "10.30." + (id / 250) + "." + (id % 250 + 1);
    }

    protected MockHttpServletRequestBuilder web(MockHttpServletRequestBuilder builder, TestUser user) {
        return builder.cookie(user.cookie()).header("X-Requested-With", "lifora-web").header("X-Forwarded-For", clientIp(user));
    }

    protected MockHttpServletRequestBuilder desktop(MockHttpServletRequestBuilder builder, TestUser user) {
        return builder.header("Authorization", "Bearer " + user.token()).header("X-Forwarded-For", clientIp(user));
    }

    protected JsonNode getJson(String url, TestUser user) throws Exception {
        String body = mockMvc.perform(get(url).cookie(user.cookie()).header("X-Forwarded-For", clientIp(user)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    protected JsonNode postJson(String url, TestUser user, String json) throws Exception {
        MvcResult res = mockMvc.perform(web(post(url), user).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is2xxSuccessful()).andReturn();
        String body = res.getResponse().getContentAsString();
        return body == null || body.isBlank() ? objectMapper.nullNode() : objectMapper.readTree(body);
    }

    protected JsonNode putJson(String url, TestUser user, String json) throws Exception {
        String body = mockMvc.perform(web(put(url), user).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    protected void disableQuietHours(TestUser user) throws Exception {
        JsonNode prefs = getJson("/api/v1/me/preferences", user);
        ((com.fasterxml.jackson.databind.node.ObjectNode) prefs).put("quietHoursEnabled", false);
        putJson("/api/v1/me/preferences", user, objectMapper.writeValueAsString(prefs));
    }
}
