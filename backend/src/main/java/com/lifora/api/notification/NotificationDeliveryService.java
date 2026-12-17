package com.lifora.api.notification;

import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.User;
import com.lifora.api.user.UserPreference;
import com.lifora.api.user.UserRepository;
import com.lifora.api.integration.IntegrationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationDeliveryService {
    private final NotificationRepository notificationRepository;
    private final PushSubscriptionRepository pushSubscriptionRepository;
    private final PreferenceService preferenceService;
    private final UserRepository userRepository;
    private final WebPushService webPushService;
    private final TelegramService telegramService;
    private final EmailService emailService;
    private final IntegrationService integrationService;

    private ZoneId zone(UserPreference pref) {
        try { return ZoneId.of(pref.getTimezone()); } catch (Exception e) { return ZoneId.of("Asia/Dhaka"); }
    }

    public boolean inQuietHours(UserPreference pref, Instant at) {
        if (!pref.isQuietHoursEnabled()) return false;
        try {
            LocalTime now = at.atZone(zone(pref)).toLocalTime();
            LocalTime start = LocalTime.parse(pref.getQuietHoursStart());
            LocalTime end = LocalTime.parse(pref.getQuietHoursEnd());
            if (start.equals(end)) return false;
            if (start.isBefore(end)) return !now.isBefore(start) && now.isBefore(end);
            return !now.isBefore(start) || now.isBefore(end);
        } catch (Exception e) {
            return false;
        }
    }

    public Instant quietHoursEnd(UserPreference pref, Instant at) {
        ZonedDateTime zoned = at.atZone(zone(pref));
        LocalTime end;
        try { end = LocalTime.parse(pref.getQuietHoursEnd()); } catch (Exception e) { end = LocalTime.of(7, 0); }
        ZonedDateTime candidate = zoned.toLocalDate().atTime(end).atZone(zone(pref));
        if (!candidate.toInstant().isAfter(at)) candidate = candidate.plusDays(1);
        return candidate.toInstant();
    }

    @Transactional
    public Notification deliver(Notification notification, boolean force) {
        if (notification.getDeliveredAt() != null) return notification;
        UserPreference pref = preferenceService.getOrCreate(notification.getUserId());
        Instant now = Instant.now();
        String priority = notification.getPriority() == null ? "NORMAL" : notification.getPriority().toUpperCase(Locale.ROOT);
        boolean urgentBypass = Set.of("HIGH", "URGENT").contains(priority);
        if (!force && !urgentBypass && inQuietHours(pref, notification.getScheduledAt() != null ? notification.getScheduledAt() : now)) {
            Instant resume = quietHoursEnd(pref, notification.getScheduledAt() != null ? notification.getScheduledAt() : now);
            notification.setScheduledAt(resume);
            return notificationRepository.save(notification);
        }
        if (notification.getScheduledAt() != null && notification.getScheduledAt().isAfter(now.plusSeconds(2)) && !force) {
            return notification;
        }
        notification.setDeliveredAt(now);

        if (pref.isWebPushEnabled() && webPushService.isConfigured()) {
            boolean any = false;
            int failed = 0;
            int expired = 0;
            for (PushSubscription sub : pushSubscriptionRepository.findByUserId(notification.getUserId())) {
                WebPushService.SendOutcome outcome = webPushService.sendWithOutcome(sub, notification.getTitle(), notification.getMessage(), notification.getActionUrl());
                if (outcome == WebPushService.SendOutcome.SENT) {
                    any = true;
                } else if (outcome == WebPushService.SendOutcome.GONE) {
                    pushSubscriptionRepository.delete(sub);
                    expired++;
                } else if (outcome == WebPushService.SendOutcome.FAILED) {
                    failed++;
                }
            }
            if (any) notification.setWebPushSentAt(now);
            if (failed > 0) {
                log.warn("Web push delivery failure notificationId={} failedSubscriptions={}", notification.getId(), failed);
            }
            if (expired > 0) {
                log.info("Removed expired web push subscriptions notificationId={} expiredSubscriptions={}", notification.getId(), expired);
            }
        }
        if (pref.isTelegramEnabled()) {
            String chatId = pref.getTelegramChatId() != null && !pref.getTelegramChatId().isBlank() ? pref.getTelegramChatId() : null;
            String text = "LIFORA · " + notification.getTitle() + "\n" + notification.getMessage();
            boolean sent = false;
            if (integrationService.isConnected(notification.getUserId(), IntegrationService.TELEGRAM)) {
                sent = integrationService.sendTelegramNotification(notification.getUserId(), text);
            } else if (chatId != null && telegramService.isConfigured()) {
                sent = telegramService.send(chatId, text);
            }
            if (sent) notification.setTelegramSentAt(now);
        }
        if (pref.isEmailEnabled()) {
            User user = userRepository.findById(notification.getUserId()).orElse(null);
            if (user != null) {
                boolean sent = false;
                if (integrationService.isConnected(notification.getUserId(), IntegrationService.GMAIL)) {
                    sent = integrationService.sendEmailNotification(notification.getUserId(), user.getEmail(),
                            "LIFORA · " + notification.getTitle(), notification.getMessage());
                } else if (emailService.isConfigured()) {
                    sent = emailService.send(user.getEmail(), "LIFORA · " + notification.getTitle(), notification.getMessage());
                }
                if (sent) notification.setEmailSentAt(now);
            }
        }
        return notificationRepository.save(notification);
    }

    @Transactional
    public int processDue() {
        List<Notification> due = notificationRepository.findByDeliveredAtIsNullAndScheduledAtLessThanEqualOrderByScheduledAtAsc(Instant.now());
        int count = 0;
        for (Notification n : due) {
            try {
                deliver(n, false);
                count++;
            } catch (Exception e) {
                log.warn("Notification delivery error id={}: {}", n.getId(), e.getClass().getSimpleName());
            }
        }
        return count;
    }
}
