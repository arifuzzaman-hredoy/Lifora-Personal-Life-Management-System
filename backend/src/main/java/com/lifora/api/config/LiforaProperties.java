package com.lifora.api.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "lifora")
public class LiforaProperties {
    private String jwtSecret;
    private int jwtExpirationDays = 7;
    private boolean cookieSecure = false;
    private String frontendUrl = "http://localhost:3000";
    private boolean registrationEnabled = true;
    private List<String> corsOrigins = new ArrayList<>();
    private long automationPollMs = 30000;
    private long notificationPollMs = 20000;
    private Ai ai = new Ai();
    private Vapid vapid = new Vapid();
    private Telegram telegram = new Telegram();
    private Mail mail = new Mail();
    private Integrations integrations = new Integrations();

    @Getter
    @Setter
    public static class Ai {
        private boolean enabled = true;
        private String baseUrl = "https://text.pollinations.ai/openai";
        private String model = "openai";
        private String apiKey = "";
        private String encryptionKey = "";
        private int freeCatalogTtlDays = 45;
        private int maxOutputTokens = 8192;
        private int timeoutSeconds = 35;
    }

    @Getter
    @Setter
    public static class Vapid {
        private String publicKey = "";
        private String privateKey = "";
        private String subject = "mailto:lifora@oxytumzone.com";
    }

    @Getter
    @Setter
    public static class Telegram {
        private String botToken = "";
        private String defaultChatId = "";
    }

    @Getter
    @Setter
    public static class Mail {
        private boolean enabled = false;
        private String from = "LIFORA <no-reply@oxytumzone.com>";
    }

    @Getter
    @Setter
    public static class Integrations {
        private String telegramBaseUrl = "https://api.telegram.org";
    }
}
