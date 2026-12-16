package com.lifora.api.habit;

import com.lifora.api.common.ApiException;
import com.lifora.api.habit.HabitDtos.*;
import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.UserPreference;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HabitService {
    private final HabitRepository habitRepository;
    private final HabitLogRepository habitLogRepository;
    private final PreferenceService preferenceService;

    private ZoneId zone(Long userId) {
        try {
            UserPreference pref = preferenceService.getOrCreate(userId);
            return ZoneId.of(pref.getTimezone());
        } catch (Exception e) {
            return ZoneId.of("Asia/Dhaka");
        }
    }

    @Transactional
    public ToggleResult toggle(Long userId, Long habitId, LocalDate date, String note) {
        Habit habit = habitRepository.findByIdAndUserId(habitId, userId)
                .orElseThrow(() -> ApiException.notFound("Habit not found"));
        LocalDate day = date != null ? date : LocalDate.now(zone(userId));
        if (day.isAfter(LocalDate.now(zone(userId)))) {
            throw ApiException.badRequest("Cannot complete a habit for a future date");
        }
        HabitLog log = habitLogRepository.findByHabitIdAndLogDate(habitId, day).orElse(null);
        boolean nowCompleted;
        if (log == null) {
            log = new HabitLog();
            log.setUserId(userId);
            log.setHabitId(habitId);
            log.setLogDate(day);
            log.setCompleted(true);
            log.setNote(note);
            nowCompleted = true;
        } else {
            nowCompleted = !log.isCompleted();
            log.setCompleted(nowCompleted);
            if (note != null) log.setNote(note);
        }
        habitLogRepository.save(log);
        HabitOverview overview = buildOverview(habit, habitLogRepository.findByUserIdAndLogDateBetween(userId, day.minusDays(370), day), day);
        return new ToggleResult(nowCompleted, overview.currentStreak(), overview.periodCompleted(), overview.periodTarget());
    }

    public List<HabitOverview> overview(Long userId, LocalDate from, LocalDate to) {
        ZoneId zone = zone(userId);
        LocalDate today = LocalDate.now(zone);
        LocalDate end = to != null ? to : today;
        LocalDate start = from != null ? from : end.minusDays(29);
        List<Habit> habits = habitRepository.findByUserId(userId).stream()
                .sorted(Comparator.comparing(Habit::getId)).toList();
        List<HabitLog> rangeLogs = habitLogRepository.findByUserIdAndLogDateBetween(userId, start.minusDays(400), end);
        List<HabitOverview> result = new ArrayList<>();
        for (Habit habit : habits) {
            List<HabitLog> logs = rangeLogs.stream().filter(l -> Objects.equals(l.getHabitId(), habit.getId())).toList();
            result.add(buildOverview(habit, logs, today));
        }
        return result;
    }

    private HabitOverview buildOverview(Habit habit, List<HabitLog> allLogs, LocalDate today) {
        Set<LocalDate> completed = allLogs.stream().filter(HabitLog::isCompleted).map(HabitLog::getLogDate).collect(Collectors.toSet());
        String freq = habit.getFrequency() == null ? "DAILY" : habit.getFrequency().toUpperCase(Locale.ROOT);
        int target = Math.max(1, habit.getTargetPerPeriod());

        boolean todayCompleted = completed.contains(today);
        int currentStreak;
        int bestStreak;
        int periodCompleted;
        int periodTarget = target;
        LocalDate periodStart;
        LocalDate periodEnd;

        if ("DAILY".equals(freq)) {
            currentStreak = dailyStreak(completed, today);
            bestStreak = bestDailyStreak(completed, today);
            LocalDate windowStart = today.minusDays(29);
            periodStart = windowStart;
            periodEnd = today;
            periodCompleted = (int) completed.stream().filter(d -> !d.isBefore(windowStart) && !d.isAfter(today)).count();
            periodTarget = target * 30;
        } else if ("WEEKLY".equals(freq)) {
            periodStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            periodEnd = periodStart.plusDays(6);
            periodCompleted = countBetween(completed, periodStart, periodEnd);
            currentStreak = periodStreak(completed, today, true, target);
            bestStreak = bestPeriodStreak(completed, today, true, target);
        } else {
            periodStart = today.withDayOfMonth(1);
            periodEnd = today.with(TemporalAdjusters.lastDayOfMonth());
            periodCompleted = countBetween(completed, periodStart, periodEnd);
            currentStreak = periodStreak(completed, today, false, target);
            bestStreak = bestPeriodStreak(completed, today, false, target);
        }

        // Last 30-day completion rate against expected target (for daily habits: target per day).
        LocalDate rangeStart = today.minusDays(29);
        long completedInRange = completed.stream().filter(d -> !d.isBefore(rangeStart) && !d.isAfter(today)).count();
        double expected = "DAILY".equals(freq) ? 30.0 * target : ("WEEKLY".equals(freq) ? (30.0 / 7.0) * target : (30.0 / 30.0) * target);
        double completionRate = expected <= 0 ? 0 : Math.min(100.0, Math.round((completedInRange / expected) * 1000.0) / 10.0);
        double periodProgress = Math.min(100.0, Math.round((periodCompleted * 1000.0) / (periodTarget * 10.0)));

        List<LogPoint> points = completed.stream().filter(d -> !d.isBefore(rangeStart)).sorted().map(d -> new LogPoint(d, true)).toList();
        return new HabitOverview(habit, todayCompleted, currentStreak, bestStreak, periodCompleted, periodTarget, periodProgress, completionRate, (int) completedInRange, points);
    }

    private int countBetween(Set<LocalDate> completed, LocalDate start, LocalDate end) {
        return (int) completed.stream().filter(d -> !d.isBefore(start) && !d.isAfter(end)).count();
    }

    private int dailyStreak(Set<LocalDate> completed, LocalDate today) {
        LocalDate cursor = completed.contains(today) ? today : today.minusDays(1);
        int streak = 0;
        while (completed.contains(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    private int bestDailyStreak(Set<LocalDate> completed, LocalDate today) {
        List<LocalDate> dates = completed.stream().filter(d -> !d.isAfter(today)).sorted().toList();
        int best = 0, run = 0;
        LocalDate prev = null;
        for (LocalDate d : dates) {
            if (prev != null && d.equals(prev.plusDays(1))) run++; else run = 1;
            best = Math.max(best, run);
            prev = d;
        }
        return best;
    }

    private int periodStreak(Set<LocalDate> completed, LocalDate today, boolean weekly, int target) {
        int streak = 0;
        LocalDate start = weekly ? today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) : today.withDayOfMonth(1);
        LocalDate end = weekly ? start.plusDays(6) : today.with(TemporalAdjusters.lastDayOfMonth());
        // If current period is not yet complete, start counting from previous period.
        LocalDate cursor = start;
        if (countBetween(completed, start, end) < target) {
            cursor = weekly ? start.minusWeeks(1) : start.minusMonths(1);
        }
        for (int i = 0; i < 520; i++) {
            LocalDate pStart = cursor;
            LocalDate pEnd = weekly ? cursor.plusDays(6) : cursor.with(TemporalAdjusters.lastDayOfMonth());
            if (countBetween(completed, pStart, pEnd) >= target) {
                streak++;
                cursor = weekly ? cursor.minusWeeks(1) : cursor.minusMonths(1);
            } else break;
        }
        return streak;
    }

    private int bestPeriodStreak(Set<LocalDate> completed, LocalDate today, boolean weekly, int target) {
        if (completed.isEmpty()) return 0;
        LocalDate first = completed.stream().min(LocalDate::compareTo).orElse(today);
        LocalDate cursor = weekly ? first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) : first.withDayOfMonth(1);
        LocalDate currentStart = weekly ? today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) : today.withDayOfMonth(1);
        int best = 0, run = 0;
        while (!cursor.isAfter(currentStart)) {
            LocalDate pEnd = weekly ? cursor.plusDays(6) : cursor.with(TemporalAdjusters.lastDayOfMonth());
            if (countBetween(completed, cursor, pEnd) >= target) {
                run++;
                best = Math.max(best, run);
            } else run = 0;
            cursor = weekly ? cursor.plusWeeks(1) : cursor.plusMonths(1);
        }
        return best;
    }
}
