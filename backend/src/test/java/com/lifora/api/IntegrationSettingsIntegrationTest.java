package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifora.api.ai.provider.AiKeyCipher;
import com.lifora.api.integration.IntegrationService;
import com.lifora.api.integration.IntegrationSetting;
import com.lifora.api.integration.IntegrationSettingRepository;
import com.lifora.api.integration.MailSenderFactory;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Gmail SMTP and Telegram configuration: encryption, masking, validation, connection testing,
 * ownership and authentication. SMTP is mocked; Telegram talks to a local Bot API mock.
 */
class IntegrationSettingsIntegrationTest extends IntegrationTestSupport {

    static HttpServer telegramServer;
    static int telegramPort;
    static final java.util.concurrent.atomic.AtomicInteger SEND_MESSAGES = new java.util.concurrent.atomic.AtomicInteger();

    static {
        try {
            telegramServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            telegramPort = telegramServer.getAddress().getPort();
            telegramServer.createContext("/", exchange -> {
                String path = exchange.getRequestURI().getPath();
                String response;
                if (path.contains("bad-token")) {
                    response = "{\"ok\":false,\"description\":\"Unauthorized\"}";
                    exchange.sendResponseHeaders(401, response.getBytes(StandardCharsets.UTF_8).length);
                } else if (path.endsWith("/getMe")) {
                    response = "{\"ok\":true,\"result\":{\"username\":\"lifora_test_bot\"}}";
                    exchange.sendResponseHeaders(200, response.getBytes(StandardCharsets.UTF_8).length);
                } else if (path.endsWith("/getChat")) {
                    response = "{\"ok\":true,\"result\":{\"title\":\"Test Chat\"}}";
                    exchange.sendResponseHeaders(200, response.getBytes(StandardCharsets.UTF_8).length);
                } else if (path.endsWith("/sendMessage")) {
                    SEND_MESSAGES.incrementAndGet();
                    response = "{\"ok\":true,\"result\":{\"message_id\":1}}";
                    exchange.sendResponseHeaders(200, response.getBytes(StandardCharsets.UTF_8).length);
                } else {
                    response = "{\"ok\":false,\"description\":\"Not Found\"}";
                    exchange.sendResponseHeaders(404, response.getBytes(StandardCharsets.UTF_8).length);
                }
                exchange.getResponseBody().write(response.getBytes(StandardCharsets.UTF_8));
                exchange.close();
            });
            telegramServer.start();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void telegramBaseUrl(DynamicPropertyRegistry registry) {
        registry.add("lifora.integrations.telegram-base-url", () -> "http://127.0.0.1:" + telegramPort);
    }

    @AfterAll
    static void stopServer() {
        telegramServer.stop(0);
    }

    @MockitoBean MailSenderFactory mailSenderFactory;
    @Autowired IntegrationSettingRepository repository;
    @Autowired AiKeyCipher cipher;
    @Autowired IntegrationService integrationService;

    private static final String APP_PASSWORD = "abcd efgh ijkl mnop";
    private static final String BOT_TOKEN = "123456789:AAHdqTcvCH1vGWJxfSeofSAs0K5PALDsaw";

    private void saveGmail(TestUser user) throws Exception {
        putJson("/api/v1/integrations/gmail", user, objectMapper.writeValueAsString(Map.of(
                "host", "smtp.gmail.com", "port", 587, "username", "owner@example.com", "password", APP_PASSWORD,
                "security", "STARTTLS", "senderName", "LIFORA", "senderEmail", "owner@example.com")));
    }

    private void saveTelegram(TestUser user, String token, boolean notifications) throws Exception {
        putJson("/api/v1/integrations/telegram", user, objectMapper.writeValueAsString(Map.of(
                "botToken", token, "chatId", "123456789", "botUsername", "@lifora_test_bot", "notificationsEnabled", notifications)));
    }

    @Test
    void gmailCredentialsAreEncryptedMaskedAndNeverReturned() throws Exception {
        TestUser user = register("integration-gmail");
        mockMvc.perform(web(put("/api/v1/integrations/gmail"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"not-an-email\",\"password\":\"x\"}"))
                .andExpect(status().isBadRequest());

        JsonNode saved = putJson("/api/v1/integrations/gmail", user, objectMapper.writeValueAsString(Map.of(
                "host", "smtp.gmail.com", "port", 587, "username", "owner@example.com", "password", APP_PASSWORD,
                "security", "STARTTLS", "senderName", "LIFORA", "senderEmail", "owner@example.com")));
        assertThat(saved.path("configured").asBoolean()).isTrue();
        assertThat(saved.path("secretMask").asText()).isEqualTo("…mnop");
        assertThat(objectMapper.writeValueAsString(saved)).doesNotContain(APP_PASSWORD);

        IntegrationSetting stored = repository.findByUserIdAndType(user.id(), IntegrationService.GMAIL).orElseThrow();
        assertThat(stored.getSecretEncrypted()).isNotNull().doesNotContain(APP_PASSWORD);
        assertThat(cipher.decrypt(stored.getSecretEncrypted())).isEqualTo(APP_PASSWORD);

        // Saving again without a password keeps the existing encrypted secret.
        putJson("/api/v1/integrations/gmail", user, "{\"senderName\":\"Renamed\"}");
        assertThat(cipher.decrypt(repository.findByUserIdAndType(user.id(), IntegrationService.GMAIL).orElseThrow().getSecretEncrypted())).isEqualTo(APP_PASSWORD);
    }

    @Test
    void gmailConnectionTestAndTestEmailUseTheConfiguredSender() throws Exception {
        TestUser user = register("integration-gmail-test");
        JavaMailSenderImpl sender = mock(JavaMailSenderImpl.class);
        when(mailSenderFactory.create(any())).thenReturn(sender);
        saveGmail(user);

        JsonNode success = postJson("/api/v1/integrations/gmail/test", user, "{}");
        assertThat(success.path("ok").asBoolean()).isTrue();
        assertThat(success.path("integration").path("status").asText()).isEqualTo("CONNECTED");
        verify(sender).testConnection();

        doThrow(new MailAuthenticationException("bad credentials")).when(sender).testConnection();
        JsonNode failure = postJson("/api/v1/integrations/gmail/test", user, "{}");
        assertThat(failure.path("ok").asBoolean()).isFalse();
        assertThat(failure.path("message").asText()).contains("Authentication failed");
        assertThat(failure.path("integration").path("status").asText()).isEqualTo("FAILED");
        // The saved configuration survives a failed test.
        assertThat(cipher.decrypt(repository.findByUserIdAndType(user.id(), IntegrationService.GMAIL).orElseThrow().getSecretEncrypted())).isEqualTo(APP_PASSWORD);

        JsonNode email = postJson("/api/v1/integrations/gmail/test-email", user, "{}");
        assertThat(email.path("ok").asBoolean()).isTrue();
        verify(sender, atLeastOnce()).send(any(org.springframework.mail.SimpleMailMessage.class));
    }

    @Test
    void telegramConnectionAndTestMessageUseTheBotApi() throws Exception {
        TestUser user = register("integration-telegram");
        mockMvc.perform(web(put("/api/v1/integrations/telegram"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"botToken\":\"short\",\"chatId\":\"123\"}"))
                .andExpect(status().isBadRequest());

        JsonNode saved = putJson("/api/v1/integrations/telegram", user, objectMapper.writeValueAsString(Map.of(
                "botToken", BOT_TOKEN, "chatId", "123456789", "botUsername", "@lifora_test_bot", "notificationsEnabled", true)));
        assertThat(saved.path("configured").asBoolean()).isTrue();
        assertThat(saved.path("secretMask").asText()).isEqualTo("…Dsaw");
        assertThat(objectMapper.writeValueAsString(saved)).doesNotContain(BOT_TOKEN);
        IntegrationSetting stored = repository.findByUserIdAndType(user.id(), IntegrationService.TELEGRAM).orElseThrow();
        assertThat(stored.getSecretEncrypted()).doesNotContain(BOT_TOKEN);

        JsonNode test = postJson("/api/v1/integrations/telegram/test", user, "{}");
        assertThat(test.path("ok").asBoolean()).isTrue();
        assertThat(test.path("message").asText()).contains("lifora_test_bot");

        int before = SEND_MESSAGES.get();
        JsonNode message = postJson("/api/v1/integrations/telegram/test-message", user, "{}");
        assertThat(message.path("ok").asBoolean()).isTrue();
        assertThat(SEND_MESSAGES.get()).isEqualTo(before + 1);

        // Notification delivery only when the user enabled it explicitly.
        assertThat(integrationService.sendTelegramNotification(user.id(), "hello")).isTrue();
        putJson("/api/v1/integrations/telegram", user, "{\"chatId\":\"123456789\",\"notificationsEnabled\":false}");
        assertThat(integrationService.sendTelegramNotification(user.id(), "hello")).isFalse();
    }

    @Test
    void invalidTelegramTokenIsReportedWithoutLeakingIt() throws Exception {
        TestUser user = register("integration-telegram-bad");
        String badToken = "123456789:AAbad-token-value-123456789012345";
        saveTelegram(user, badToken, false);
        JsonNode test = postJson("/api/v1/integrations/telegram/test", user, "{}");
        assertThat(test.path("ok").asBoolean()).isFalse();
        String json = objectMapper.writeValueAsString(test);
        assertThat(json).doesNotContain(badToken);
        assertThat(json).doesNotContain("bot" + badToken.substring(0, 10));
        assertThat(test.path("integration").path("status").asText()).isEqualTo("FAILED");
    }

    @Test
    void integrationsAreOwnerScoped() throws Exception {
        TestUser alice = register("integration-owner-a");
        TestUser bob = register("integration-owner-b");
        saveGmail(alice);

        JsonNode bobOverview = getJson("/api/v1/integrations", bob);
        assertThat(bobOverview.path("gmail").path("configured").asBoolean()).isFalse();
        mockMvc.perform(web(post("/api/v1/integrations/gmail/test"), bob)).andExpect(status().isNotFound());
        mockMvc.perform(web(post("/api/v1/integrations/gmail/test-email"), bob)).andExpect(status().isNotFound());
        mockMvc.perform(web(delete("/api/v1/integrations/gmail"), bob)).andExpect(status().isNoContent());
        assertThat(repository.findByUserIdAndType(alice.id(), IntegrationService.GMAIL)).isPresent();
    }

    @Test
    void integrationEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/integrations")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v1/integrations/gmail").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/integrations/telegram/test")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/integrations/telegram")).andExpect(status().isUnauthorized());
    }
}
