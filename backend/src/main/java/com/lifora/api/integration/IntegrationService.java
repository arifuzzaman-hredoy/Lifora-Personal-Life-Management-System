package com.lifora.api.integration;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifora.api.ai.provider.AiKeyCipher;
import com.lifora.api.common.ApiException;
import com.lifora.api.config.LiforaProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.util.*;

/**
 * Per-user Gmail SMTP and Telegram configuration with encrypted credentials.
 *
 * Secrets are encrypted with the existing AES-256-GCM cipher, only a mask is ever returned, and
 * neither the secret nor the provider URL (Telegram embeds the token in it) is logged.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class IntegrationService {
    public static final String GMAIL = IntegrationSetting.GMAIL;
    public static final String TELEGRAM = IntegrationSetting.TELEGRAM;

    private final IntegrationSettingRepository repository;
    private final AiKeyCipher cipher;
    private final ObjectMapper objectMapper;
    private final LiforaProperties properties;
    private final MailSenderFactory mailSenderFactory;

    public record GmailRequest(String host, Integer port, String username, String password, String security,
                               String senderName, String senderEmail) {}

    public record TelegramRequest(String botToken, String chatId, String botUsername, Boolean notificationsEnabled) {}

    public record GmailConfig(String host, int port, String username, String security, String senderName, String senderEmail) {}

    public record TelegramConfig(String chatId, String botUsername, boolean notificationsEnabled) {}

    // ------------------------------------------------------------------ views

    public Map<String, Object> overview(Long userId) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("gmail", view(repository.findByUserIdAndType(userId, GMAIL).orElse(null), GMAIL));
        out.put("telegram", view(repository.findByUserIdAndType(userId, TELEGRAM).orElse(null), TELEGRAM));
        out.put("gmailDefaults", Map.of("host", "smtp.gmail.com", "port", 587, "security", "STARTTLS"));
        return out;
    }

    private Map<String, Object> view(IntegrationSetting setting, String type) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("type", type);
        v.put("configured", setting != null && setting.getSecretEncrypted() != null);
        v.put("enabled", setting != null && setting.isEnabled());
        v.put("status", setting == null ? "NOT_CONFIGURED" : setting.getStatus());
        v.put("secretMask", setting == null ? null : setting.getSecretMask());
        v.put("lastError", setting == null ? null : setting.getLastError());
        v.put("lastTestedAt", setting == null ? null : setting.getLastTestedAt());
        v.put("config", setting == null ? Map.of() : parse(setting.getConfigJson()));
        return v;
    }

    // ------------------------------------------------------------------ Gmail

    @Transactional
    public Map<String, Object> saveGmail(Long userId, GmailRequest request) {
        if (request == null) throw ApiException.badRequest("Gmail configuration is required");
        IntegrationSetting setting = repository.findByUserIdAndType(userId, GMAIL).orElseGet(() -> newSetting(userId, GMAIL));
        GmailConfig existing = setting.getConfigJson() == null ? null : gmailConfig(setting);

        String host = blankToDefault(request.host(), existing != null ? existing.host() : "smtp.gmail.com");
        int port = request.port() == null ? (existing != null ? existing.port() : 587) : request.port();
        if (port < 1 || port > 65535) throw ApiException.badRequest("SMTP port must be between 1 and 65535");
        String username = requireEmail(firstNonBlank(request.username(), existing != null ? existing.username() : null), "SMTP username");
        String senderEmail = requireEmail(firstNonBlank(request.senderEmail(), existing != null ? existing.senderEmail() : null, username), "Sender email");
        String security = request.security() == null || request.security().isBlank()
                ? (existing != null ? existing.security() : "STARTTLS") : normalizeSecurity(request.security());
        String senderName = firstNonBlank(request.senderName(), existing != null ? existing.senderName() : null, "LIFORA");

        if (request.password() != null && !request.password().isBlank()) {
            applySecret(setting, request.password().trim());
        } else if (setting.getSecretEncrypted() == null) {
            throw ApiException.badRequest("An SMTP app password is required");
        }
        setting.setConfigJson(write(new GmailConfig(host, port, username, security, senderName, senderEmail)));
        touch(setting);
        return view(repository.save(setting), GMAIL);
    }

    private String firstNonBlank(String... values) {
        for (String value : values) if (value != null && !value.isBlank()) return value;
        return null;
    }

    public Map<String, Object> testGmail(Long userId) {
        IntegrationSetting setting = owned(userId, GMAIL);
        GmailConfig config = gmailConfig(setting);
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            JavaMailSenderImpl sender = sender(setting, config);
            sender.testConnection();
            markConnected(setting);
            result.put("ok", true);
            result.put("message", "Connected to " + config.host() + ":" + config.port());
        } catch (Exception e) {
            markFailed(setting, mailError(e));
            result.put("ok", false);
            result.put("message", mailError(e));
        }
        result.put("integration", view(setting, GMAIL));
        return result;
    }

    public Map<String, Object> sendTestEmail(Long userId) {
        IntegrationSetting setting = owned(userId, GMAIL);
        GmailConfig config = gmailConfig(setting);
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            JavaMailSenderImpl sender = sender(setting, config);
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(config.senderEmail());
            message.setTo(config.senderEmail());
            message.setSubject("LIFORA SMTP test");
            message.setText("This is a test email sent by LIFORA using your Gmail SMTP configuration.\n\nIf you received it, your email integration works.");
            sender.send(message);
            markConnected(setting);
            result.put("ok", true);
            result.put("message", "Test email sent to " + config.senderEmail());
        } catch (Exception e) {
            markFailed(setting, mailError(e));
            result.put("ok", false);
            result.put("message", mailError(e));
        }
        result.put("integration", view(setting, GMAIL));
        return result;
    }

    private JavaMailSenderImpl sender(IntegrationSetting setting, GmailConfig config) {
        String password = cipher.decrypt(setting.getSecretEncrypted());
        return (JavaMailSenderImpl) mailSenderFactory.create(new MailSenderFactory.MailSettings(
                config.host(), config.port(), config.username(), password, config.security()));
    }

    private GmailConfig gmailConfig(IntegrationSetting setting) {
        Map<String, String> config = parse(setting.getConfigJson());
        return new GmailConfig(
                blankToDefault(config.get("host"), "smtp.gmail.com"),
                config.get("port") == null ? 587 : Integer.parseInt(config.get("port")),
                config.get("username"),
                normalizeSecurity(config.get("security")),
                blankToDefault(config.get("senderName"), "LIFORA"),
                blankToDefault(config.get("senderEmail"), config.get("username")));
    }

    private String normalizeSecurity(String security) {
        String value = security == null ? "STARTTLS" : security.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("SSL", "TLS", "STARTTLS", "NONE").contains(value)) throw ApiException.badRequest("Security must be SSL, TLS, STARTTLS or NONE");
        return value;
    }

    private String mailError(Exception e) {
        String name = e.getClass().getSimpleName();
        if (name.contains("AuthenticationFailed") || name.contains("MailAuthentication")) return "Authentication failed - use a Gmail App Password, not your normal password";
        if (name.contains("MailConnect")) return "Could not connect to the SMTP server - check host, port and security";
        if (name.contains("MailSend") || name.contains("MailException")) return "The SMTP server rejected the message - check your Gmail settings";
        return "SMTP error (" + name + ")";
    }

    // ------------------------------------------------------------------ Telegram

    @Transactional
    public Map<String, Object> saveTelegram(Long userId, TelegramRequest request) {
        if (request == null) throw ApiException.badRequest("Telegram configuration is required");
        String chatId = request.chatId() == null ? "" : request.chatId().trim();
        if (chatId.isBlank()) throw ApiException.badRequest("Chat ID is required");
        if (chatId.length() > 64 || !chatId.matches("[A-Za-z0-9_@\\-]+")) throw ApiException.badRequest("Chat ID has an invalid format");
        if (request.botUsername() != null && request.botUsername().length() > 64) throw ApiException.badRequest("Bot username is too long");
        IntegrationSetting setting = repository.findByUserIdAndType(userId, TELEGRAM).orElseGet(() -> newSetting(userId, TELEGRAM));
        if (request.botToken() != null && !request.botToken().isBlank()) {
            String token = request.botToken().trim();
            if (!token.matches("\\d{5,}:[A-Za-z0-9_-]{20,}")) throw ApiException.badRequest("Bot token format is invalid");
            applySecret(setting, token);
        } else if (setting.getSecretEncrypted() == null) {
            throw ApiException.badRequest("A bot token is required");
        }
        setting.setConfigJson(write(new TelegramConfig(chatId, request.botUsername() == null ? null : request.botUsername().trim(),
                Boolean.TRUE.equals(request.notificationsEnabled()))));
        touch(setting);
        return view(repository.save(setting), TELEGRAM);
    }

    public Map<String, Object> testTelegram(Long userId) {
        IntegrationSetting setting = owned(userId, TELEGRAM);
        TelegramConfig config = telegramConfig(setting);
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            JsonNode me = telegramCall(setting, "getMe", null, true);
            JsonNode chat = telegramCall(setting, "getChat", Map.of("chat_id", config.chatId()), true);
            markConnected(setting);
            result.put("ok", true);
            result.put("message", "Connected as @" + me.path("result").path("username").asText("bot") + " · chat: " + chat.path("result").path("title").asText(config.chatId()));
        } catch (TelegramFailure e) {
            markFailed(setting, e.getMessage());
            result.put("ok", false);
            result.put("message", e.getMessage());
        }
        result.put("integration", view(setting, TELEGRAM));
        return result;
    }

    public Map<String, Object> sendTestTelegram(Long userId) {
        IntegrationSetting setting = owned(userId, TELEGRAM);
        TelegramConfig config = telegramConfig(setting);
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            telegramCall(setting, "sendMessage", Map.of("chat_id", config.chatId(), "text", "LIFORA test message - your Telegram integration works."), true);
            markConnected(setting);
            result.put("ok", true);
            result.put("message", "Test message sent");
        } catch (TelegramFailure e) {
            markFailed(setting, e.getMessage());
            result.put("ok", false);
            result.put("message", e.getMessage());
        }
        result.put("integration", view(setting, TELEGRAM));
        return result;
    }

    private TelegramConfig telegramConfig(IntegrationSetting setting) {
        Map<String, String> config = parse(setting.getConfigJson());
        return new TelegramConfig(config.get("chatId"), config.get("botUsername"), Boolean.parseBoolean(config.getOrDefault("notificationsEnabled", "false")));
    }

    /** Calls the Bot API. The URL contains the token, so it is never logged or put into exception messages. */
    private JsonNode telegramCall(IntegrationSetting setting, String method, Map<String, Object> body, boolean requireOk) {
        String token = cipher.decrypt(setting.getSecretEncrypted());
        String base = properties.getIntegrations().getTelegramBaseUrl().replaceAll("/$", "");
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(7000);
        factory.setReadTimeout(7000);
        RestClient client = RestClient.builder().requestFactory(factory).build();
        try {
            String response;
            if (body == null) {
                response = client.get().uri(base + "/bot" + token + "/" + method).retrieve().body(String.class);
            } else {
                response = client.post().uri(base + "/bot" + token + "/" + method)
                        .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(String.class);
            }
            JsonNode root = response == null ? objectMapper.createObjectNode() : objectMapper.readTree(response);
            if (requireOk && !root.path("ok").asBoolean(false)) {
                throw new TelegramFailure(root.path("description").asText("Telegram rejected the request"));
            }
            return root;
        } catch (TelegramFailure e) {
            throw e;
        } catch (Exception e) {
            String name = e.getClass().getSimpleName();
            if (name.contains("Unauthorized")) throw new TelegramFailure("Telegram rejected the bot token");
            if (name.contains("NotFound")) throw new TelegramFailure("Telegram API not found");
            if (name.contains("BadRequest")) throw new TelegramFailure("Telegram rejected the chat ID or request");
            throw new TelegramFailure("Telegram is unreachable (" + name + ")");
        }
    }

    private static class TelegramFailure extends RuntimeException {
        TelegramFailure(String message) {
            super(message);
        }
    }

    // ------------------------------------------------------------------ delivery

    public boolean isConnected(Long userId, String type) {
        return repository.findByUserIdAndType(userId, type)
                .map(s -> s.isEnabled() && "CONNECTED".equals(s.getStatus()) && s.getSecretEncrypted() != null)
                .orElse(false);
    }

    /** Sends a notification through the user's own Telegram bot when connected and enabled. */
    public boolean sendTelegramNotification(Long userId, String text) {
        IntegrationSetting setting = repository.findByUserIdAndType(userId, TELEGRAM).orElse(null);
        if (setting == null || !isConnected(userId, TELEGRAM)) return false;
        TelegramConfig config = telegramConfig(setting);
        if (!config.notificationsEnabled()) return false;
        try {
            telegramCall(setting, "sendMessage", Map.of("chat_id", config.chatId(), "text", text), true);
            return true;
        } catch (Exception e) {
            log.warn("Telegram notification via user integration failed: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    /** Sends a notification through the user's own SMTP configuration when connected. */
    public boolean sendEmailNotification(Long userId, String to, String subject, String body) {
        IntegrationSetting setting = repository.findByUserIdAndType(userId, GMAIL).orElse(null);
        if (setting == null || !isConnected(userId, GMAIL) || to == null || to.isBlank()) return false;
        try {
            GmailConfig config = gmailConfig(setting);
            JavaMailSenderImpl sender = sender(setting, config);
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(config.senderEmail());
            message.setTo(to);
            message.setSubject(subject == null ? "LIFORA notification" : subject);
            message.setText(body == null ? "" : body);
            sender.send(message);
            return true;
        } catch (Exception e) {
            log.warn("Email notification via user integration failed: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    // ------------------------------------------------------------------ shared

    @Transactional
    public void disconnect(Long userId, String type) {
        repository.findByUserIdAndType(userId, type).ifPresent(repository::delete);
    }

    private IntegrationSetting owned(Long userId, String type) {
        return repository.findByUserIdAndType(userId, type).orElseThrow(() -> ApiException.notFound("Integration is not configured"));
    }

    private IntegrationSetting newSetting(Long userId, String type) {
        IntegrationSetting setting = new IntegrationSetting();
        setting.setUserId(userId);
        setting.setType(type);
        return setting;
    }

    private void applySecret(IntegrationSetting setting, String secret) {
        setting.setSecretEncrypted(cipher.encrypt(secret));
        setting.setSecretMask(mask(secret));
    }

    static String mask(String secret) {
        if (secret == null || secret.length() <= 4) return "…";
        return "…" + secret.substring(secret.length() - 4);
    }

    private void touch(IntegrationSetting setting) {
        setting.setStatus("CONFIGURED");
        setting.setLastError(null);
        setting.setEnabled(true);
    }

    private void markConnected(IntegrationSetting setting) {
        setting.setStatus("CONNECTED");
        setting.setLastError(null);
        setting.setLastTestedAt(java.time.Instant.now());
        repository.save(setting);
    }

    private void markFailed(IntegrationSetting setting, String message) {
        setting.setStatus("FAILED");
        setting.setLastError(message == null ? null : message.substring(0, Math.min(300, message.length())));
        setting.setLastTestedAt(java.time.Instant.now());
        repository.save(setting);
    }

    private String requireEmail(String value, String field) {
        String email = value == null ? "" : value.trim();
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[A-Za-z]{2,}$")) throw ApiException.badRequest(field + " must be a valid email address");
        return email;
    }

    private String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private Map<String, String> parse(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, String>>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw ApiException.badRequest("Invalid integration configuration");
        }
    }
}
