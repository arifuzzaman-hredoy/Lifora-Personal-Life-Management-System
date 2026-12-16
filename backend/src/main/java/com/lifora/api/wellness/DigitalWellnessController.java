package com.lifora.api.wellness;

import com.lifora.api.security.AuthUser;
import com.lifora.api.user.PreferenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/digital-wellness")
@RequiredArgsConstructor
public class DigitalWellnessController {
    private final FocusSessionRepository focusRepository;
    private final DigitalUsageLogRepository usageRepository;
    private final DistractionLogRepository distractionRepository;
    private final DetoxPlanRepository detoxRepository;
    private final PreferenceService preferenceService;

    public record UsagePoint(LocalDate date, int usageMinutes, int focusMinutes) {}
    public record DigitalWellnessOverview(int focusMinutes30d, int focusSessions30d, int focusMinutes7d, double avgDistractions,
                                          LocalDate from, LocalDate to, int usageMinutes, Map<String, Integer> usageByCategory,
                                          int distractionEvents, int distractionMinutes, List<UsagePoint> dailyUsage,
                                          DetoxPlan activeDetox, List<FocusSession> recentFocusSessions) {}

    @GetMapping("/overview")
    public DigitalWellnessOverview overview(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                            @AuthenticationPrincipal AuthUser user) {
        ZoneId zone = resolveZone(user.id());
        LocalDate today = LocalDate.now(zone);
        LocalDate end = to != null ? to : today;
        LocalDate start = from != null ? from : end.minusDays(29);
        List<FocusSession> sessions = focusRepository.findByUserId(user.id());
        List<FocusSession> completed = sessions.stream().filter(s -> "COMPLETED".equals(s.getStatus())).toList();
        int focusMin30 = completed.stream().filter(s -> s.getStartAt() != null && inRange(s.getStartAt().atZone(zone).toLocalDate(), start, end))
                .mapToInt(s -> s.getActualMinutes() == null ? 0 : s.getActualMinutes()).sum();
        List<FocusSession> sessions30 = completed.stream().filter(s -> s.getStartAt() != null && inRange(s.getStartAt().atZone(zone).toLocalDate(), start, end)).toList();
        int focusMin7 = completed.stream().filter(s -> s.getStartAt() != null && inRange(s.getStartAt().atZone(zone).toLocalDate(), today.minusDays(6), today))
                .mapToInt(s -> s.getActualMinutes() == null ? 0 : s.getActualMinutes()).sum();
        double avgDist = sessions30.stream().mapToInt(FocusSession::getDistractionCount).average().orElse(0);
        avgDist = Math.round(avgDist * 10.0) / 10.0;

        List<DigitalUsageLog> usage = usageRepository.findByUserId(user.id()).stream()
                .filter(u -> u.getLogDate() != null && inRange(u.getLogDate(), start, end)).toList();
        int usageMinutes = usage.stream().mapToInt(DigitalUsageLog::getMinutes).sum();
        Map<String, Integer> byCategory = new LinkedHashMap<>();
        usage.stream().collect(Collectors.groupingBy(u -> u.getCategory() == null ? "OTHER" : u.getCategory(), Collectors.summingInt(DigitalUsageLog::getMinutes)))
                .forEach(byCategory::put);
        List<DistractionLog> distractions = distractionRepository.findByUserId(user.id()).stream()
                .filter(d -> d.getOccurredAt() != null && inRange(d.getOccurredAt().atZone(zone).toLocalDate(), start, end)).toList();
        List<UsagePoint> daily = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            int um = usageRepository.findByUserId(user.id()).stream().filter(u -> d.equals(u.getLogDate())).mapToInt(DigitalUsageLog::getMinutes).sum();
            int fm = completed.stream().filter(s -> s.getStartAt() != null && d.equals(s.getStartAt().atZone(zone).toLocalDate()))
                    .mapToInt(s -> s.getActualMinutes() == null ? 0 : s.getActualMinutes()).sum();
            daily.add(new UsagePoint(d, um, fm));
        }
        DetoxPlan active = detoxRepository.findByUserId(user.id()).stream()
                .filter(p -> !end.isBefore(p.getStartDate()) && !end.isAfter(p.getEndDate()) && !"COMPLETED".equals(p.getStatus()))
                .findFirst().orElse(null);
        List<FocusSession> recent = sessions.stream().sorted(java.util.Comparator.comparing(FocusSession::getId, java.util.Comparator.reverseOrder())).limit(10).toList();
        return new DigitalWellnessOverview(focusMin30, sessions30.size(), focusMin7, avgDist, start, end, usageMinutes, byCategory,
                distractions.size(), distractions.stream().mapToInt(DistractionLog::getDurationMinutes).sum(), daily, active, recent);
    }

    private ZoneId resolveZone(Long userId) {
        try { return ZoneId.of(preferenceService.getOrCreate(userId).getTimezone()); } catch (Exception e) { return ZoneId.of("Asia/Dhaka"); }
    }

    private boolean inRange(LocalDate d, LocalDate start, LocalDate end) {
        return !d.isBefore(start) && !d.isAfter(end);
    }
}
