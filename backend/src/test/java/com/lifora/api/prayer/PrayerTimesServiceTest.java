package com.lifora.api.prayer;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PrayerTimesServiceTest {

    private Map<String, String> timings() {
        Map<String, String> t = new LinkedHashMap<>();
        t.put("Fajr", "05:12");
        t.put("Sunrise", "06:28");
        t.put("Dhuhr", "12:02");
        t.put("Asr", "15:12");
        t.put("Maghrib", "17:34");
        t.put("Isha", "18:48");
        return t;
    }

    @Test
    void providerTimesAreParsedAndSuffixesDropped() {
        assertEquals("05:12", PrayerTimesService.parseTime("05:12 (BST)"));
        assertEquals("17:34", PrayerTimesService.parseTime(" 17:34"));
        assertEquals("09:05", PrayerTimesService.parseTime("9:05"));
        assertNull(PrayerTimesService.parseTime(null));
        assertNull(PrayerTimesService.parseTime("not a time"));
        assertNull(PrayerTimesService.parseTime("25:00"));
    }

    @Test
    void nextPrayerMovesThroughTheDay() {
        PrayerTimesService.Next morning = PrayerTimesService.nextPrayer(timings(), LocalTime.of(4, 0));
        assertEquals("Fajr", morning.label());
        assertEquals(LocalTime.of(5, 12), morning.time());
        assertEquals(72, morning.minutes());

        PrayerTimesService.Next noon = PrayerTimesService.nextPrayer(timings(), LocalTime.of(12, 30));
        assertEquals("Asr", noon.label());

        PrayerTimesService.Next evening = PrayerTimesService.nextPrayer(timings(), LocalTime.of(18, 0));
        assertEquals("Isha", evening.label());
    }

    @Test
    void afterIshaTheNextPrayerIsTomorrowsFajr() {
        PrayerTimesService.Next afterIsha = PrayerTimesService.nextPrayer(timings(), LocalTime.of(23, 0));
        assertEquals("Fajr (tomorrow)", afterIsha.label());
        assertEquals(LocalTime.of(5, 12), afterIsha.time());
        assertEquals(372, afterIsha.minutes());
    }
}
