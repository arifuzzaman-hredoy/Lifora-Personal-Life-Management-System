package com.lifora.api.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifora.api.config.LiforaProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import nl.martijndwars.webpush.PushService;
import org.apache.http.HttpResponse;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.Security;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class WebPushService {
    static {
        // web-push loads VAPID keys through the "BC" JCA provider, so it must be registered first.
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    private final LiforaProperties properties;
    private final ObjectMapper objectMapper;
    private PushService pushService;

    @PostConstruct
    void init() {
        String pub = properties.getVapid().getPublicKey();
        String priv = properties.getVapid().getPrivateKey();
        if (pub != null && !pub.isBlank() && priv != null && !priv.isBlank()) {
            try {
                pushService = new PushService(pub.trim(), priv.trim(), properties.getVapid().getSubject());
                log.info("Web Push enabled with VAPID keys");
            } catch (Throwable e) {
                pushService = null;
                log.warn("Web Push disabled: could not initialise VAPID push service ({})", e.getClass().getSimpleName());
            }
        } else {
            log.info("Web Push disabled: LIFORA_VAPID_PUBLIC_KEY / LIFORA_VAPID_PRIVATE_KEY not configured");
        }
    }

    public boolean isConfigured() {
        return pushService != null;
    }

    public String getPublicKey() {
        return isConfigured() ? properties.getVapid().getPublicKey() : null;
    }

    public boolean send(PushSubscription sub, String title, String body, String url) {
        if (!isConfigured()) return false;
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("title", title);
            payload.put("body", body);
            payload.put("url", url == null ? "/notifications" : url);
            String json = objectMapper.writeValueAsString(payload);
            nl.martijndwars.webpush.Notification notification = new nl.martijndwars.webpush.Notification(
                    sub.getEndpoint(), sub.getP256dh(), sub.getAuth(), json.getBytes(StandardCharsets.UTF_8));
            HttpResponse response = pushService.send(notification);
            int status = response.getStatusLine().getStatusCode();
            boolean ok = status >= 200 && status < 300;
            if (!ok) log.warn("Web push failed for subscription id={} with HTTP {}", sub.getId(), status);
            return ok;
        } catch (Exception e) {
            log.warn("Web push delivery failed for subscription id={}: {}", sub.getId(), e.getClass().getSimpleName());
            return false;
        }
    }
}
