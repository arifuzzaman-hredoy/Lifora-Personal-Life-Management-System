package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifora.api.notification.NotificationRepository;
import com.lifora.api.prayer.PrayerReminderService;
import com.lifora.api.prayer.PrayerReminderSetting;
import com.lifora.api.prayer.PrayerReminderSettingRepository;
import com.lifora.api.prayer.PrayerTimesService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PrayerReminderIntegrationTest extends IntegrationTestSupport {
    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");

    @Autowired PrayerReminderService reminderService;
    @Autowired PrayerReminderSettingRepository settingRepository;
    @Autowired NotificationRepository notificationRepository;

    private PrayerTimesService.PrayerDay day(String date) {
        Map<String, String> timings = new LinkedHashMap<>();
        timings.put("Fajr", "05:21");
        timings.put("Sunrise", "06:11");
        timings.put("Dhuhr", "11:59");
        timings.put("Asr", "15:39");
        timings.put("Maghrib", "17:15");
        timings.put("Isha", "18:37");
        return new PrayerTimesService.PrayerDay(date, true, null, "Rangpur", "Bangladesh", "Asia/Dhaka",
                "University of Islamic Sciences, Karachi", 1, 1, timings, "04:51", "Fajr", "05:21", 100L,
                "Aladhan API (api.aladhan.com)");
    }

    @Test
    void reminderSettingsValidateAndPersistPerPrayer() throws Exception {
        TestUser user = register("prayer-rem");
        JsonNode initial = getJson("/api/v1/prayer-times/reminders", user);
        assertThat(initial.path("timezone").asText()).isEqualTo("Asia/Dhaka");
        assertThat(initial.path("fajrMinutes").isNull()).isTrue();

        mockMvc.perform(web(put("/api/v1/prayer-times/reminders"), user).contentType("application/json")
                        .content("{\"fajrMinutes\":15,\"dhuhrMinutes\":0,\"asrMinutes\":200}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(web(put("/api/v1/prayer-times/reminders"), user).contentType("application/json")
                        .content("{\"fajrMinutes\":-1}"))
                .andExpect(status().isBadRequest());

        JsonNode saved = putJson("/api/v1/prayer-times/reminders", user,
                "{\"fajrMinutes\":15,\"dhuhrMinutes\":0,\"asrMinutes\":null,\"maghribMinutes\":10,\"ishaMinutes\":null}");
        assertThat(saved.path("fajrMinutes").asInt()).isEqualTo(15);
        assertThat(saved.path("asrMinutes").isNull()).isTrue();

        TestUser other = register("prayer-rem-other");
        assertThat(getJson("/api/v1/prayer-times/reminders", other).path("fajrMinutes").isNull()).isTrue();
        JsonNode reloaded = getJson("/api/v1/prayer-times/reminders", user);
        assertThat(reloaded.path("maghribMinutes").asInt()).isEqualTo(10);
    }

    @Test
    void remindersFireOncePerPrayerPerDayWithOffsetAndDateChange() throws Exception {
        TestUser user = register("prayer-fire");
        putJson("/api/v1/prayer-times/reminders", user,
                "{\"fajrMinutes\":15,\"dhuhrMinutes\":0,\"asrMinutes\":0,\"maghribMinutes\":10,\"ishaMinutes\":null}");
        PrayerReminderSetting setting = settingRepository.findByUserId(user.id()).orElseThrow();
        String date = "2026-12-17";

        // 05:05 -> Fajr at 05:21 minus 15 min = 05:06, not yet due.
        assertThat(reminderService.processDay(setting, day(date), ZonedDateTime.of(2026, 12, 17, 5, 5, 0, 0, DHAKA))).isZero();
        // 05:07 -> Fajr reminder fires.
        assertThat(reminderService.processDay(setting, day(date), ZonedDateTime.of(2026, 12, 17, 5, 7, 0, 0, DHAKA))).isEqualTo(1);
        // Duplicate prevention.
        assertThat(reminderService.processDay(setting, day(date), ZonedDateTime.of(2026, 12, 17, 5, 8, 0, 0, DHAKA))).isZero();
        // Disabled Isha never fires even at its time.
        assertThat(reminderService.processDay(setting, day(date), ZonedDateTime.of(2026, 12, 17, 18, 37, 0, 0, DHAKA))).isZero();
        // Dhuhr with offset 0 fires inside the short window around prayer time.
        assertThat(reminderService.processDay(setting, day(date), ZonedDateTime.of(2026, 12, 17, 12, 1, 0, 0, DHAKA))).isEqualTo(1);
        // Maghrib at 17:05 (10 min before 17:15).
        assertThat(reminderService.processDay(setting, day(date), ZonedDateTime.of(2026, 12, 17, 17, 5, 0, 0, DHAKA))).isEqualTo(1);
        // A stale day never fires (date-change handling).
        assertThat(reminderService.processDay(setting, day("2026-12-16"), ZonedDateTime.of(2026, 12, 17, 5, 7, 0, 0, DHAKA))).isZero();

        var notifications = notificationRepository.findByUserIdAndSourceAndSourceRef(user.id(), "PRAYER_REMINDER", "Fajr:" + date);
        assertThat(notifications).hasSize(1);
        assertThat(notifications.get(0).getTitle()).isEqualTo("Fajr in 15 min");
        assertThat(notifications.get(0).getPriority()).isEqualTo("HIGH");
        assertThat(notifications.get(0).getActionUrl()).isEqualTo("/dashboard?widget=prayer");
        assertThat(notifications.get(0).getDeliveredAt()).isNotNull();

        // Next day fires again for the same prayer (new date reference).
        assertThat(reminderService.processDay(setting, day("2026-12-18"), ZonedDateTime.of(2026, 12, 18, 5, 7, 0, 0, DHAKA))).isEqualTo(1);
        assertThat(reminderService.processDay(setting, day("2026-12-18"), ZonedDateTime.of(2026, 12, 18, 5, 50, 0, 0, DHAKA))).isZero();
    }

    @Test
    void unavailableProviderSkipsGracefully() throws Exception {
        TestUser user = register("prayer-unavailable");
        putJson("/api/v1/prayer-times/reminders", user, "{\"fajrMinutes\":10}");
        PrayerReminderSetting setting = settingRepository.findByUserId(user.id()).orElseThrow();
        PrayerTimesService.PrayerDay unavailable = new PrayerTimesService.PrayerDay("2026-12-17", false,
                "Prayer times are temporarily unavailable.", "Rangpur", "Bangladesh", "Asia/Dhaka", null, 1, 1,
                Map.of(), null, null, null, null, "Aladhan");
        assertThat(reminderService.processDay(setting, unavailable, ZonedDateTime.of(2026, 12, 17, 5, 11, 0, 0, DHAKA))).isZero();
        assertThat(notificationRepository.findByUserIdAndSourceAndSourceRef(user.id(), "PRAYER_REMINDER", "Fajr:2026-12-17")).isEmpty();
    }
}
