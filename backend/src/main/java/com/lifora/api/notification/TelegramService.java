package com.lifora.api.notification;

import com.lifora.api.config.LiforaProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class TelegramService {
    private final LiforaProperties properties;

    public boolean isConfigured() {
        String token = properties.getTelegram().getBotToken();
        return token != null && !token.isBlank();
    }

    public boolean send(String chatId, String text) {
        if (!isConfigured() || chatId == null || chatId.isBlank()) return false;
        try {
            String token = properties.getTelegram().getBotToken().trim();
            RestClient.create("https://api.telegram.org")
                    .post()
                    .uri("/bot{token}/sendMessage", token)
                    .body(Map.of("chat_id", chatId.trim(), "text", text, "disable_web_page_preview", true))
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception e) {
            log.warn("Telegram delivery failed: {}", e.getClass().getSimpleName());
            return false;
        }
    }
}
