package com.lifora.api.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifora.api.config.LiforaProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import nl.martijndwars.webpush.PushService;
import org.apache.http.HttpResponse;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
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
    private CloseableHttpClient httpClient;
    private String effectivePublicKey;

    @PostConstruct
    void init() {
        String pub = properties.getVapid().getPublicKey();
        String priv = properties.getVapid().getPrivateKey();
        if (pub != null && !pub.isBlank() && priv != null && !priv.isBlank()) {
            try {
                // The public key served to browsers must belong to the private key used to sign VAPID
                // JWTs, otherwise the browser push service rejects every delivery with HTTP 403.
                String derived = derivePublicKey(priv.trim());
                if (!pub.trim().equals(derived)) {
                    log.warn("Configured VAPID public key does not match the private key; serving the public key derived from the private key");
                }
                effectivePublicKey = derived;
                pushService = new PushService(derived, priv.trim(), properties.getVapid().getSubject());
                httpClient = HttpClients.custom()
                        .setDefaultRequestConfig(org.apache.http.client.config.RequestConfig.custom()
                                .setConnectTimeout(15_000).setConnectionRequestTimeout(15_000).setSocketTimeout(25_000).build())
                        .build();
                log.info("Web Push enabled with VAPID keys");
            } catch (Throwable e) {
                pushService = null;
                effectivePublicKey = null;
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
        return isConfigured() ? effectivePublicKey : null;
    }

    /** Derives the uncompressed P-256 public key (base64url) from a base64url-encoded private key. */
    static String derivePublicKey(String privateKeyBase64Url) throws Exception {
        byte[] raw = java.util.Base64.getUrlDecoder().decode(privateKeyBase64Url);
        java.math.BigInteger s = new java.math.BigInteger(1, raw);
        org.bouncycastle.jce.spec.ECNamedCurveParameterSpec params = org.bouncycastle.jce.ECNamedCurveTable.getParameterSpec("prime256v1");
        org.bouncycastle.math.ec.ECPoint q = params.getG().multiply(s).normalize();
        if (q.isInfinity()) throw new IllegalArgumentException("Invalid VAPID private key");
        byte[] uncompressed = new byte[65];
        uncompressed[0] = 0x04;
        System.arraycopy(to32(q.getAffineXCoord().getEncoded()), 0, uncompressed, 1, 32);
        System.arraycopy(to32(q.getAffineYCoord().getEncoded()), 0, uncompressed, 33, 32);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(uncompressed);
    }

    private static byte[] to32(byte[] value) {
        byte[] out = new byte[32];
        if (value.length > 32) System.arraycopy(value, value.length - 32, out, 0, 32);
        else System.arraycopy(value, 0, out, 32 - value.length, value.length);
        return out;
    }

    public enum SendOutcome { SENT, GONE, FAILED, DISABLED }

    public boolean send(PushSubscription sub, String title, String body, String url) {
        return sendWithOutcome(sub, title, body, url) == SendOutcome.SENT;
    }

    /**
     * Sends a Web Push message and classifies the result so callers can clean up expired subscriptions
     * (HTTP 404/410) and log delivery failures without leaking notification content or endpoints.
     */
    public SendOutcome sendWithOutcome(PushSubscription sub, String title, String body, String url) {
        if (!isConfigured()) return SendOutcome.DISABLED;
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("title", title);
            payload.put("body", body);
            payload.put("url", url == null ? "/notifications" : url);
            String json = objectMapper.writeValueAsString(payload);
            nl.martijndwars.webpush.Notification notification = new nl.martijndwars.webpush.Notification(
                    sub.getEndpoint(), sub.getP256dh(), sub.getAuth(), json.getBytes(StandardCharsets.UTF_8));
            HttpPost post = pushService.preparePost(notification, nl.martijndwars.webpush.Encoding.AES128GCM);
            // web-push 5.1.2 pads the p256ecdsa value with '=' although base64url in HTTP headers must be
            // unpadded; FCM rejects the padded header with HTTP 403 "crypto-key header had invalid format".
            org.apache.http.Header cryptoKey = post.getFirstHeader("Crypto-Key");
            if (cryptoKey != null) post.setHeader("Crypto-Key", stripBase64Padding(cryptoKey.getValue()));
            try (CloseableHttpResponse response = httpClient.execute(post)) {
                int status = response.getStatusLine().getStatusCode();
                if (status >= 200 && status < 300) return SendOutcome.SENT;
                if (status == 404 || status == 410) {
                    log.info("Web push subscription id={} is expired (HTTP {})", sub.getId(), status);
                    return SendOutcome.GONE;
                }
                log.warn("Web push failed for subscription id={} with HTTP {} ({})", sub.getId(), status, responseDetail(response));
                return SendOutcome.FAILED;
            }
        } catch (Exception e) {
            log.warn("Web push delivery failed for subscription id={}: {}", sub.getId(), e.getClass().getSimpleName());
            return SendOutcome.FAILED;
        }
    }

    static String stripBase64Padding(String headerValue) {
        // Remove only the trailing base64url padding of each parameter value, never the '=' that
        // separates a parameter name (p256ecdsa=) from its value.
        return headerValue == null ? null : headerValue.replaceAll("=+(?=;|$)", "");
    }

    /** Short, content-free description of a push service error response for diagnostics. */
    private static String responseDetail(HttpResponse response) {
        try {
            if (response.getEntity() == null) return response.getStatusLine().getReasonPhrase();
            String text = org.apache.http.util.EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8).trim();
            if (text.isEmpty()) return response.getStatusLine().getReasonPhrase();
            return text.length() > 160 ? text.substring(0, 160) : text;
        } catch (Exception e) {
            return response.getStatusLine().getReasonPhrase();
        }
    }

    /** Only well-known browser push services are accepted, preventing outbound requests to arbitrary hosts. */
    public static boolean isAllowedEndpoint(String endpoint) {
        if (endpoint == null || endpoint.isBlank() || endpoint.length() > 990) return false;
        try {
            java.net.URI uri = java.net.URI.create(endpoint.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) return false;
            String host = uri.getHost().toLowerCase(java.util.Locale.ROOT);
            return host.equals("fcm.googleapis.com")
                    || host.endsWith(".push.services.mozilla.com")
                    || host.endsWith(".push.apple.com")
                    || host.endsWith(".notify.windows.com")
                    || host.endsWith(".notify.windows.com.cn");
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
