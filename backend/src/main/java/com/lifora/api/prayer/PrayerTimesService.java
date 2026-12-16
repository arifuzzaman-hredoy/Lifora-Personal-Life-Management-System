package com.lifora.api.prayer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifora.api.personalprofile.PersonalProfile;
import com.lifora.api.personalprofile.PersonalProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prayer times for the owner's configured city, fetched from the free Aladhan API.
 * Times are never hardcoded or computed locally - the provider's values and method are returned as-is.
 * Results are cached per city/method/date for a few hours.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PrayerTimesService {
    private static final String SOURCE = "Aladhan API (api.aladhan.com)";
    private static final Pattern TIME = Pattern.compile("^\\s*(\\d{1,2}:\\d{2})");
    private static final DateTimeFormatter API_DATE = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Dhaka");

    private final PersonalProfileRepository profileRepository;
    private final ObjectMapper objectMapper;

    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public record PrayerDay(
            String date, boolean available, String error, String city, String country, String timezone,
            String methodName, int method, int asrSchool, Map<String, String> timings,
            String wakeUpTime, String nextPrayer, String nextPrayerTime, Long minutesUntilNext, String source) {}

    private record CacheEntry(PrayerDay value, Instant expiresAt) {}

    public PrayerDay day(Long userId, LocalDate requestedDate) {
        LocalDate date = requestedDate == null ? LocalDate.now(DEFAULT_ZONE) : requestedDate;
        PersonalProfile profile = profileRepository.findByUserId(userId).stream().findFirst().orElse(null);
        String city = profile != null && notBlank(profile.getPrayerCity()) ? profile.getPrayerCity().trim() : "Rangpur";
        String country = profile != null && notBlank(profile.getPrayerCountry()) ? profile.getPrayerCountry().trim() : "Bangladesh";
        int method = profile != null && profile.getPrayerMethod() != null ? profile.getPrayerMethod() : 1;
        int school = profile != null && profile.getPrayerAsrSchool() != null ? profile.getPrayerAsrSchool() : 1;
        int wakeBefore = profile != null && profile.getWakeBeforeFajrMinutes() != null ? profile.getWakeBeforeFajrMinutes() : 30;

        String key = city.toLowerCase(Locale.ROOT) + "|" + country.toLowerCase(Locale.ROOT) + "|" + method + "|" + school + "|" + date;
        CacheEntry cached = cache.get(key);
        if (cached != null && cached.expiresAt().isAfter(Instant.now())) return cached.value();

        try {
            PrayerDay value = fetch(city, country, method, school, date, wakeBefore);
            cache.put(key, new CacheEntry(value, Instant.now().plus(6, ChronoUnit.HOURS)));
            return value;
        } catch (Exception e) {
            log.warn("Prayer times unavailable for {}: {}", city, e.getClass().getSimpleName());
            return new PrayerDay(date.toString(), false, "Prayer times are temporarily unavailable. Please try again later.",
                    city, country, DEFAULT_ZONE.getId(), null, method, school, Map.of(), null, null, null, null, SOURCE);
        }
    }

    private PrayerDay fetch(String city, String country, int method, int school, LocalDate date, int wakeBefore) throws Exception {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(6000);
        factory.setReadTimeout(12000);
        RestClient client = RestClient.builder().requestFactory(factory).build();

        String body = client.get()
                .uri("https://api.aladhan.com/v1/timingsByCity/{date}?city={city}&country={country}&method={method}&school={school}",
                        date.format(API_DATE), city, country, method, school)
                .retrieve()
                .body(String.class);
        if (body == null || body.isBlank()) throw new IllegalStateException("empty response");

        JsonNode root = objectMapper.readTree(body);
        if (root.path("code").asInt() != 200) throw new IllegalStateException("provider code " + root.path("code").asInt());
        JsonNode data = root.path("data");
        JsonNode raw = data.path("timings");
        Map<String, String> timings = new LinkedHashMap<>();
        for (String name : List.of("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")) {
            String parsed = parseTime(raw.path(name).asText(null));
            if (parsed != null) timings.put(name, parsed);
        }
        if (!timings.containsKey("Fajr")) throw new IllegalStateException("provider returned no Fajr time");

        String timezone = data.path("meta").path("timezone").asText(DEFAULT_ZONE.getId());
        String methodName = data.path("meta").path("method").path("name").asText("Method " + method);
        ZoneId zone;
        try {
            zone = ZoneId.of(timezone);
        } catch (Exception e) {
            zone = DEFAULT_ZONE;
            timezone = DEFAULT_ZONE.getId();
        }

        Next next = nextPrayer(timings, LocalTime.now(zone));
        String wakeUp = timings.containsKey("Fajr")
                ? LocalTime.parse(timings.get("Fajr")).minusMinutes(wakeBefore).format(DateTimeFormatter.ofPattern("HH:mm"))
                : null;

        return new PrayerDay(date.toString(), true, null, city, country, timezone, methodName, method, school,
                Collections.unmodifiableMap(timings), wakeUp, next.label(), next.time().format(DateTimeFormatter.ofPattern("HH:mm")),
                next.minutes(), SOURCE);
    }

    static String parseTime(String raw) {
        if (raw == null) return null;
        Matcher m = TIME.matcher(raw);
        if (!m.find()) return null;
        String[] parts = m.group(1).split(":");
        int hour = Integer.parseInt(parts[0]);
        int minute = Integer.parseInt(parts[1]);
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) return null;
        return String.format(Locale.ROOT, "%02d:%02d", hour, minute);
    }

    record Next(String label, LocalTime time, long minutes) {}

    /** Next prayer (Fajr, Dhuhr, Asr, Maghrib, Isha) relative to the given local time. */
    static Next nextPrayer(Map<String, String> timings, LocalTime now) {
        for (String name : List.of("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")) {
            String value = timings.get(name);
            if (value == null) continue;
            LocalTime t = LocalTime.parse(value);
            if (t.isAfter(now)) return new Next(name, t, Duration.between(now, t).toMinutes());
        }
        LocalTime fajr = LocalTime.parse(timings.get("Fajr"));
        long minutes = Duration.between(now, fajr).toMinutes();
        if (minutes < 0) minutes += 24 * 60;
        return new Next("Fajr (tomorrow)", fajr, minutes);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
