package com.lifora.api.prayer;

import com.lifora.api.common.ApiException;
import com.lifora.api.notification.NotificationRepository;
import com.lifora.api.notification.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Scheduled prayer reminders. Times always come from {@link PrayerTimesService} (Aladhan, cached);
 * they are never hardcoded. Each prayer is deduplicated per user, prayer and Asia/Dhaka date, so
 * restarts, repeated poll ticks and date changes are safe. Reminders are HIGH priority so that
 * time-critical prayer alerts are not deferred by quiet hours.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PrayerReminderService {
    public static final ZoneId ZONE = ZoneId.of("Asia/Dhaka");
    public static final String SOURCE = "PRAYER_REMINDER";
    static final List<String> PRAYERS = List.of("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha");
    private static final int GRACE_AFTER_NOTIFY_MINUTES = 15;
    private static final int GRACE_AFTER_PRAYER_MINUTES = 5;
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final PrayerReminderSettingRepository settingRepository;
    private final PrayerTimesService prayerTimesService;
    private final NotificationRepository notificationRepository;
    private final NotificationService notificationService;

    public record ReminderSettings(Integer fajrMinutes, Integer dhuhrMinutes, Integer asrMinutes,
                                   Integer maghribMinutes, Integer ishaMinutes, String timezone) {}

    public record ReminderSettingsRequest(Integer fajrMinutes, Integer dhuhrMinutes, Integer asrMinutes,
                                          Integer maghribMinutes, Integer ishaMinutes) {}

    public ReminderSettings get(Long userId) {
        PrayerReminderSetting s = settingRepository.findByUserId(userId).orElse(null);
        return toDto(s);
    }

    @Transactional
    public ReminderSettings save(Long userId, ReminderSettingsRequest req) {
        validate(req.fajrMinutes());
        validate(req.dhuhrMinutes());
        validate(req.asrMinutes());
        validate(req.maghribMinutes());
        validate(req.ishaMinutes());
        PrayerReminderSetting s = settingRepository.findByUserId(userId).orElseGet(() -> {
            PrayerReminderSetting fresh = new PrayerReminderSetting();
            fresh.setUserId(userId);
            return fresh;
        });
        s.setFajrMinutes(req.fajrMinutes());
        s.setDhuhrMinutes(req.dhuhrMinutes());
        s.setAsrMinutes(req.asrMinutes());
        s.setMaghribMinutes(req.maghribMinutes());
        s.setIshaMinutes(req.ishaMinutes());
        return toDto(settingRepository.save(s));
    }

    private void validate(Integer minutes) {
        if (minutes != null && (minutes < 0 || minutes > 180)) {
            throw ApiException.badRequest("Reminder minutes must be between 0 and 180");
        }
    }

    private ReminderSettings toDto(PrayerReminderSetting s) {
        if (s == null) return new ReminderSettings(null, null, null, null, null, ZONE.getId());
        return new ReminderSettings(s.getFajrMinutes(), s.getDhuhrMinutes(), s.getAsrMinutes(),
                s.getMaghribMinutes(), s.getIshaMinutes(), ZONE.getId());
    }

    @Scheduled(fixedDelayString = "${lifora.prayer-reminder-poll-ms:30000}", initialDelayString = "${lifora.prayer-reminder-initial-delay-ms:35000}")
    public void poll() {
        ZonedDateTime now = ZonedDateTime.now(ZONE);
        List<PrayerReminderSetting> users;
        try {
            users = settingRepository.findByFajrMinutesIsNotNullOrDhuhrMinutesIsNotNullOrAsrMinutesIsNotNullOrMaghribMinutesIsNotNullOrIshaMinutesIsNotNull();
        } catch (Exception e) {
            log.warn("Prayer reminder poll could not load settings: {}", e.getClass().getSimpleName());
            return;
        }
        int created = 0;
        for (PrayerReminderSetting setting : users) {
            try {
                PrayerTimesService.PrayerDay day = prayerTimesService.day(setting.getUserId(), now.toLocalDate());
                if (day == null || !day.available()) continue;
                created += processDay(setting, day, now);
            } catch (Exception e) {
                log.warn("Prayer reminder failed for user id={}: {}", setting.getUserId(), e.getClass().getSimpleName());
            }
        }
        if (created > 0) log.info("Prayer reminder job created {} notification(s)", created);
    }

    /** Evaluates one user's day against the current time. Public for deterministic tests. */
    public int processDay(PrayerReminderSetting setting, PrayerTimesService.PrayerDay day, ZonedDateTime now) {
        if (setting == null || day == null || !day.available() || day.timings() == null || day.date() == null) return 0;
        LocalDate date;
        try {
            date = LocalDate.parse(day.date());
        } catch (Exception e) {
            return 0;
        }
        if (!date.equals(now.withZoneSameInstant(ZONE).toLocalDate())) return 0;
        int created = 0;
        for (String prayer : PRAYERS) {
            Integer offset = setting.minutesFor(prayer);
            if (offset == null) continue;
            String raw = day.timings().get(prayer);
            if (raw == null) continue;
            LocalTime time;
            try {
                time = LocalTime.parse(raw);
            } catch (Exception e) {
                continue;
            }
            ZonedDateTime prayerAt = date.atTime(time).atZone(ZONE);
            ZonedDateTime notifyAt = prayerAt.minusMinutes(offset);
            if (now.isBefore(notifyAt)) continue;
            if (now.isAfter(notifyAt.plusMinutes(GRACE_AFTER_NOTIFY_MINUTES))) continue;
            if (now.isAfter(prayerAt.plusMinutes(GRACE_AFTER_PRAYER_MINUTES))) continue;

            String ref = prayer + ":" + date;
            if (notificationRepository.existsByUserIdAndSourceAndSourceRef(setting.getUserId(), SOURCE, ref)) continue;

            String title = offset == 0 ? prayer + " time now" : prayer + " in " + offset + " min";
            String city = day.city() != null && !day.city().isBlank() ? day.city() : "your city";
            String message = prayer + " is at " + time.format(HH_MM) + " in " + city + " (" + day.timezone() + ").";
            notificationService.create(setting.getUserId(), title, message, "REMINDER", "HIGH",
                    "/dashboard?widget=prayer", null, SOURCE, ref, false);
            created++;
        }
        return created;
    }
}
