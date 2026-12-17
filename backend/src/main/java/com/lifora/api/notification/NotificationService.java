package com.lifora.api.notification;

import com.lifora.api.common.ApiException;
import com.lifora.api.config.LiforaProperties;
import com.lifora.api.security.AuthUser;
import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.UserPreference;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class NotificationService {
    private final NotificationRepository repository;
    private final NotificationDeliveryService deliveryService;

    public Notification create(Long userId, String title, String message, String type, String priority, String actionUrl,
                               Instant scheduledAt, String source, String sourceRef) {
        return create(userId, title, message, type, priority, actionUrl, scheduledAt, source, sourceRef, false);
    }

    @Transactional
    public Notification create(Long userId, String title, String message, String type, String priority, String actionUrl,
                               Instant scheduledAt, String source, String sourceRef, boolean force) {
        if (title == null || title.isBlank()) title = "LIFORA notification";
        if (message == null || message.isBlank()) message = title;
        Notification n = new Notification();
        n.setUserId(userId);
        n.setTitle(title.length() > 180 ? title.substring(0, 180) : title);
        n.setMessage(message);
        n.setType(type == null ? "REMINDER" : type);
        n.setPriority(priority == null ? "NORMAL" : priority);
        n.setActionUrl(actionUrl != null && actionUrl.length() > 300 ? actionUrl.substring(0, 300) : actionUrl);
        n.setScheduledAt(scheduledAt == null ? Instant.now() : scheduledAt);
        n.setSource(source == null ? "SYSTEM" : source);
        n.setSourceRef(sourceRef);
        n.setRead(false);
        n = repository.save(n);
        if (!n.getScheduledAt().isAfter(Instant.now())) {
            n = deliveryService.deliver(n, force);
        }
        return n;
    }

    public Notification createNow(Long userId, String title, String message, String type, String priority, String actionUrl, String source, String sourceRef) {
        return create(userId, title, message, type, priority, actionUrl, Instant.now(), source, sourceRef, false);
    }
}

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
class NotificationController {
    private final NotificationRepository repository;
    private final NotificationService service;
    private final NotificationDeliveryService deliveryService;
    private final PushSubscriptionRepository pushRepository;
    private final WebPushService webPushService;
    private final PreferenceService preferenceService;
    private final TelegramService telegramService;
    private final EmailService emailService;
    private final LiforaProperties properties;

    public record NotificationFeed(List<Notification> items, long unreadCount) {}
    public record CreateRequest(@NotBlank @Size(max = 180) String title, @NotBlank String message,
                                @Size(max = 24) String type, @Size(max = 12) String priority, @Size(max = 300) String actionUrl,
                                Instant scheduledAt) {}
    public record ReadRequest(Boolean read) {}
    public record SnoozeRequest(Integer minutes, Instant until) {}
    public record SubscriptionRequest(@NotBlank @Size(max = 990) String endpoint, @NotBlank @Size(max = 250) String p256dh,
                                      @NotBlank @Size(max = 250) String auth, @Size(max = 290) String userAgent) {}
    public record UnsubscribeRequest(@NotBlank String endpoint) {}
    public record PushKeyResponse(boolean enabled, String publicKey) {}

    @GetMapping
    public NotificationFeed list(@RequestParam(defaultValue = "false") boolean unreadOnly, @AuthenticationPrincipal AuthUser user) {
        List<Notification> all = repository.findByUserIdOrderByIdDesc(user.id());
        long unread = all.stream().filter(n -> !n.isRead()).count();
        List<Notification> items = unreadOnly ? all.stream().filter(n -> !n.isRead()).toList() : all;
        return new NotificationFeed(items, unread);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Notification create(@Valid @RequestBody CreateRequest req, @AuthenticationPrincipal AuthUser user) {
        String priority = req.priority() == null ? "NORMAL" : req.priority().toUpperCase(Locale.ROOT);
        if (!Set.of("LOW", "NORMAL", "HIGH", "URGENT").contains(priority)) throw ApiException.badRequest("Invalid priority");
        return service.create(user.id(), req.title(), req.message(), req.type() == null ? "REMINDER" : req.type().toUpperCase(Locale.ROOT),
                priority, req.actionUrl(), req.scheduledAt(), "MANUAL", null, false);
    }

    @PatchMapping("/{id}/read")
    public Notification markRead(@PathVariable Long id, @RequestBody(required = false) ReadRequest req, @AuthenticationPrincipal AuthUser user) {
        Notification n = repository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Notification not found"));
        boolean read = req == null || req.read() == null || req.read();
        n.setRead(read);
        n.setReadAt(read ? Instant.now() : null);
        return repository.save(n);
    }

    @PostMapping("/read-all")
    public java.util.Map<String, Object> markAllRead(@AuthenticationPrincipal AuthUser user) {
        List<Notification> unread = repository.findByUserIdAndReadFalseOrderByIdDesc(user.id());
        Instant now = Instant.now();
        for (Notification n : unread) {
            n.setRead(true);
            n.setReadAt(now);
        }
        repository.saveAll(unread);
        return java.util.Map.of("updated", unread.size());
    }

    @PostMapping("/{id}/snooze")
    @Transactional
    public Notification snooze(@PathVariable Long id, @Valid @RequestBody SnoozeRequest req, @AuthenticationPrincipal AuthUser user) {
        Notification n = repository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Notification not found"));
        Instant until;
        if (req.until() != null) {
            until = req.until();
        } else {
            int minutes = req.minutes() == null ? 60 : req.minutes();
            if (minutes < 1 || minutes > 10080) throw ApiException.badRequest("Snooze minutes must be between 1 and 10080");
            until = Instant.now().plus(Duration.ofMinutes(minutes));
        }
        if (!until.isAfter(Instant.now())) throw ApiException.badRequest("Snooze time must be in the future");
        n.setRead(false);
        n.setReadAt(null);
        n.setScheduledAt(until);
        n.setSnoozedUntil(until);
        n.setDeliveredAt(null);
        n.setDesktopDeliveredAt(null);
        n.setWebPushSentAt(null);
        n.setTelegramSentAt(null);
        n.setEmailSentAt(null);
        return repository.save(n);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        Notification n = repository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Notification not found"));
        repository.delete(n);
    }

    @PostMapping("/test")
    public Notification test(@AuthenticationPrincipal AuthUser user) {
        return service.create(user.id(), "Test notification", "This is a test notification from LIFORA. If you can read this, in-app delivery is working.",
                "SYSTEM", "NORMAL", "/notifications", Instant.now(), "TEST", null, true);
    }

    // --- Desktop channel polling ---
    @GetMapping("/desktop/pending")
    public List<Notification> desktopPending(@AuthenticationPrincipal AuthUser user) {
        UserPreference pref = preferenceService.getOrCreate(user.id());
        if (!pref.isDesktopEnabled()) return List.of();
        return repository.findByUserIdAndReadFalseAndScheduledAtLessThanEqualAndDesktopDeliveredAtIsNullOrderByScheduledAtAsc(user.id(), Instant.now())
                .stream().filter(n -> n.getDeliveredAt() != null).limit(20).toList();
    }

    @PostMapping("/desktop/{id}/ack")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desktopAck(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        Notification n = repository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Notification not found"));
        n.setDesktopDeliveredAt(Instant.now());
        repository.save(n);
    }

    // --- Web Push ---
    @GetMapping("/push/public-key")
    public PushKeyResponse pushKey() {
        return new PushKeyResponse(webPushService.isConfigured(), webPushService.getPublicKey());
    }

    @PostMapping("/push/subscribe")
    @Transactional
    public java.util.Map<String, Object> subscribe(@Valid @RequestBody SubscriptionRequest req, @AuthenticationPrincipal AuthUser user) {
        String endpoint = req.endpoint().trim();
        if (!WebPushService.isAllowedEndpoint(endpoint)) {
            throw ApiException.badRequest("Push endpoint must be a valid HTTPS browser push service URL");
        }
        try {
            byte[] p256dh = java.util.Base64.getUrlDecoder().decode(req.p256dh().trim());
            byte[] auth = java.util.Base64.getUrlDecoder().decode(req.auth().trim());
            if (p256dh.length != 65 || auth.length < 16) throw ApiException.badRequest("Invalid push subscription keys");
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Invalid push subscription keys");
        }
        PushSubscription sub = pushRepository.findByEndpoint(endpoint).orElse(null);
        if (sub != null && !sub.getUserId().equals(user.id())) {
            throw ApiException.conflict("This browser push subscription belongs to another account");
        }
        if (sub == null) sub = new PushSubscription();
        sub.setUserId(user.id());
        sub.setEndpoint(endpoint);
        sub.setP256dh(req.p256dh().trim());
        sub.setAuth(req.auth().trim());
        sub.setUserAgent(req.userAgent());
        pushRepository.save(sub);
        return java.util.Map.of("subscribed", true);
    }

    @PostMapping("/push/unsubscribe")
    @Transactional
    public java.util.Map<String, Object> unsubscribe(@Valid @RequestBody UnsubscribeRequest req, @AuthenticationPrincipal AuthUser user) {
        boolean removed = false;
        java.util.Optional<PushSubscription> found = pushRepository.findByEndpoint(req.endpoint().trim());
        if (found.isPresent() && found.get().getUserId().equals(user.id())) {
            pushRepository.delete(found.get());
            removed = true;
        }
        return java.util.Map.of("unsubscribed", removed);
    }

    // --- Integration status for settings ---
    @GetMapping("/channels/status")
    public java.util.Map<String, Object> channelStatus(@AuthenticationPrincipal AuthUser user) {
        UserPreference pref = preferenceService.getOrCreate(user.id());
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("inApp", true);
        m.put("webPushConfigured", webPushService.isConfigured());
        m.put("webPushSubscriptions", pushRepository.findByUserId(user.id()).size());
        m.put("desktopConfigured", true);
        m.put("telegramConfigured", telegramService.isConfigured());
        m.put("emailConfigured", emailService.isConfigured());
        m.put("aiConfigured", properties.getAi().isEnabled() && properties.getAi().getBaseUrl() != null && !properties.getAi().getBaseUrl().isBlank());
        m.put("quietHoursEnabled", pref.isQuietHoursEnabled());
        return m;
    }
}
