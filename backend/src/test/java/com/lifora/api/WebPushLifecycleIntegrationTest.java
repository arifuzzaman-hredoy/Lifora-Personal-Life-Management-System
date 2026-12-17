package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lifora.api.notification.PushSubscriptionRepository;
import com.lifora.api.notification.WebPushService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WebPushLifecycleIntegrationTest extends IntegrationTestSupport {

    @MockitoBean
    WebPushService webPushService;

    @Autowired
    PushSubscriptionRepository pushRepository;

    private static final String VALID_P256DH = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[65]);
    private static final String VALID_AUTH = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]);

    @BeforeEach
    void setUp() {
        reset(webPushService);
        when(webPushService.isConfigured()).thenReturn(true);
        when(webPushService.sendWithOutcome(any(), anyString(), anyString(), anyString()))
                .thenReturn(WebPushService.SendOutcome.SENT);
    }

    private Map<String, Object> body(String endpoint, String p256dh, String auth) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("endpoint", endpoint);
        b.put("p256dh", p256dh);
        b.put("auth", auth);
        b.put("userAgent", "JUnit Browser");
        return b;
    }

    private String endpoint() {
        return "https://fcm.googleapis.com/fcm/send/junit-" + UUID.randomUUID();
    }

    private void enableWebPush(TestUser user) throws Exception {
        disableQuietHours(user);
        JsonNode prefs = getJson("/api/v1/me/preferences", user);
        ((ObjectNode) prefs).put("webPushEnabled", true);
        putJson("/api/v1/me/preferences", user, objectMapper.writeValueAsString(prefs));
    }

    private JsonNode testNotification(TestUser user) throws Exception {
        return postJson("/api/v1/notifications/test", user, "{}");
    }

    @Test
    void subscriptionLifecycleOwnershipValidationAndExpiredCleanup() throws Exception {
        TestUser alice = register("push-a");
        TestUser bob = register("push-b");
        enableWebPush(alice);
        enableWebPush(bob);
        String ep = endpoint();

        // Invalid endpoint host and invalid keys are rejected before persistence.
        mockMvc.perform(web(post("/api/v1/notifications/push/subscribe"), alice)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body("https://evil.example.com/push", VALID_P256DH, VALID_AUTH))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(web(post("/api/v1/notifications/push/subscribe"), alice)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body(ep, "not-base64!!", VALID_AUTH))))
                .andExpect(status().isBadRequest());
        assertTrue(pushRepository.findByUserId(alice.id()).isEmpty());

        // Subscribe, then re-subscribe idempotently on the same endpoint.
        JsonNode sub = postJson("/api/v1/notifications/push/subscribe", alice, objectMapper.writeValueAsString(body(ep, VALID_P256DH, VALID_AUTH)));
        assertTrue(sub.path("subscribed").asBoolean());
        postJson("/api/v1/notifications/push/subscribe", alice, objectMapper.writeValueAsString(body(ep, VALID_P256DH, VALID_AUTH)));
        assertEquals(1, pushRepository.findByUserId(alice.id()).size());
        assertEquals(alice.id(), pushRepository.findByEndpoint(ep).orElseThrow().getUserId());

        // Another account cannot claim or delete the same browser endpoint.
        mockMvc.perform(web(post("/api/v1/notifications/push/subscribe"), bob)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body(ep, VALID_P256DH, VALID_AUTH))))
                .andExpect(status().isConflict());
        JsonNode wrongUnsub = postJson("/api/v1/notifications/push/unsubscribe", bob, objectMapper.writeValueAsString(Map.of("endpoint", ep)));
        assertFalse(wrongUnsub.path("unsubscribed").asBoolean());
        assertEquals(alice.id(), pushRepository.findByEndpoint(ep).orElseThrow().getUserId());

        // Successful delivery marks the notification and keeps the subscription.
        JsonNode sent = testNotification(alice);
        assertFalse(sent.path("webPushSentAt").isNull());
        verify(webPushService).sendWithOutcome(any(), anyString(), anyString(), anyString());
        assertEquals(1, pushRepository.findByUserId(alice.id()).size());

        // A subscription the push service reports as gone (404/410) is cleaned up automatically.
        when(webPushService.sendWithOutcome(any(), anyString(), anyString(), anyString()))
                .thenReturn(WebPushService.SendOutcome.GONE);
        JsonNode gone = testNotification(alice);
        assertTrue(gone.path("webPushSentAt").isNull());
        assertTrue(pushRepository.findByUserId(alice.id()).isEmpty());

        // Transient failure keeps the subscription for a later retry and does not claim Web Push was sent.
        postJson("/api/v1/notifications/push/subscribe", alice, objectMapper.writeValueAsString(body(ep, VALID_P256DH, VALID_AUTH)));
        when(webPushService.sendWithOutcome(any(), anyString(), anyString(), anyString()))
                .thenReturn(WebPushService.SendOutcome.FAILED);
        JsonNode failed = testNotification(alice);
        assertTrue(failed.path("webPushSentAt").isNull());
        assertEquals(1, pushRepository.findByUserId(alice.id()).size());

        // The owner can remove the subscription; removing again is a harmless no-op.
        JsonNode unsub = postJson("/api/v1/notifications/push/unsubscribe", alice, objectMapper.writeValueAsString(Map.of("endpoint", ep)));
        assertTrue(unsub.path("unsubscribed").asBoolean());
        assertTrue(pushRepository.findByUserId(alice.id()).isEmpty());
        JsonNode again = postJson("/api/v1/notifications/push/unsubscribe", alice, objectMapper.writeValueAsString(Map.of("endpoint", ep)));
        assertFalse(again.path("unsubscribed").asBoolean());
    }

    @Test
    void endpointAllowlistAcceptsBrowserPushServicesOnly() {
        assertTrue(WebPushService.isAllowedEndpoint("https://fcm.googleapis.com/fcm/send/abc"));
        assertTrue(WebPushService.isAllowedEndpoint("https://updates.push.services.mozilla.com/wpush/v2/abc"));
        assertTrue(WebPushService.isAllowedEndpoint("https://web.push.apple.com/abc"));
        assertTrue(WebPushService.isAllowedEndpoint("https://wns2-par02p.notify.windows.com/w/?token=abc"));
        assertFalse(WebPushService.isAllowedEndpoint("http://fcm.googleapis.com/fcm/send/abc"));
        assertFalse(WebPushService.isAllowedEndpoint("https://169.254.169.254/latest/meta-data"));
        assertFalse(WebPushService.isAllowedEndpoint("https://evil.example.com/fcm/send/abc"));
        assertFalse(WebPushService.isAllowedEndpoint("https://fcm.googleapis.com.evil.example/fcm/send/abc"));
        assertFalse(WebPushService.isAllowedEndpoint("not a url"));
        assertFalse(WebPushService.isAllowedEndpoint(null));
    }
}
