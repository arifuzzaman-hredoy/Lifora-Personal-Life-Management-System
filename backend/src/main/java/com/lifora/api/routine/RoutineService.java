package com.lifora.api.routine;

import com.lifora.api.common.ApiException;
import com.lifora.api.routine.RoutineDtos.*;
import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.UserPreference;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RoutineService {
    private final RoutineRepository routineRepository;
    private final ActivityRepository activityRepository;
    private final ActivityLogRepository activityLogRepository;
    private final PreferenceService preferenceService;

    private ZoneId zone(Long userId) {
        try {
            UserPreference pref = preferenceService.getOrCreate(userId);
            return ZoneId.of(pref.getTimezone());
        } catch (Exception e) {
            return ZoneId.of("Asia/Dhaka");
        }
    }

    public List<Activity> activitiesForDate(Long userId, LocalDate date) {
        int dow = date.getDayOfWeek().getValue();
        return activityRepository.findByUserId(userId).stream()
                .filter(a -> Boolean.TRUE.equals(a.isActive()) && hasDay(a.getDaysOfWeek(), dow))
                .sorted(Comparator.comparing(Activity::getStartTime))
                .collect(Collectors.toList());
    }

    public static boolean hasDay(String daysOfWeek, int dow) {
        if (daysOfWeek == null || daysOfWeek.isBlank()) return true;
        for (String part : daysOfWeek.split(",")) {
            try {
                if (Integer.parseInt(part.trim()) == dow) return true;
            } catch (NumberFormatException ignored) {}
        }
        return false;
    }

    public List<TodayItem> today(Long userId, LocalDate date) {
        LocalDate target = date != null ? date : LocalDate.now(zone(userId));
        Map<Long, ActivityLog> logs = activityLogRepository.findByUserIdAndLogDate(userId, target).stream()
                .collect(Collectors.toMap(ActivityLog::getActivityId, l -> l, (a, b) -> a));
        Map<Long, String> routineNames = routineRepository.findByUserId(userId).stream()
                .collect(Collectors.toMap(Routine::getId, Routine::getName));
        LocalDate today = LocalDate.now(zone(userId));
        LocalTime now = LocalTime.now(zone(userId));
        List<TodayItem> items = new ArrayList<>();
        for (Activity a : activitiesForDate(userId, target)) {
            ActivityLog log = logs.get(a.getId());
            String logStatus = log == null ? null : log.getStatus();
            String status;
            if (log != null) {
                status = log.getStatus();
            } else if (target.isBefore(today) || (target.equals(today) && now.isAfter(a.getEndTime()))) {
                status = "MISSED";
            } else if (target.equals(today) && !now.isBefore(a.getStartTime()) && !now.isAfter(a.getEndTime())) {
                status = "IN_PROGRESS";
            } else {
                status = "UPCOMING";
            }
            items.add(new TodayItem(a, a.getRoutineId() == null ? null : routineNames.get(a.getRoutineId()), status, logStatus));
        }
        return items;
    }

    @Transactional
    public ActivityLog log(Long userId, Long activityId, LogRequest request) {
        Activity activity = activityRepository.findByIdAndUserId(activityId, userId)
                .orElseThrow(() -> ApiException.notFound("Activity not found"));
        LocalDate date = request.date() != null ? request.date() : LocalDate.now(zone(userId));
        String status = request.status() == null ? "COMPLETED" : request.status().trim().toUpperCase(Locale.ROOT);
        Optional<ActivityLog> existing = activityLogRepository.findByActivityIdAndLogDate(activityId, date);
        if ("CLEAR".equals(status) || "RESET".equals(status)) {
            existing.ifPresent(activityLogRepository::delete);
            return null;
        }
        if (!Set.of("COMPLETED", "SKIPPED").contains(status)) {
            throw ApiException.badRequest("status must be COMPLETED, SKIPPED or CLEAR");
        }
        ActivityLog log = existing.orElseGet(ActivityLog::new);
        log.setUserId(userId);
        log.setActivityId(activity.getId());
        log.setLogDate(date);
        log.setStatus(status);
        log.setCompletedAt("COMPLETED".equals(status) ? Instant.now() : null);
        return activityLogRepository.save(log);
    }

    public List<Conflict> conflicts(Long userId, LocalDate date) {
        LocalDate target = date != null ? date : LocalDate.now(zone(userId));
        List<Activity> list = activitiesForDate(userId, target);
        List<Conflict> conflicts = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            for (int j = i + 1; j < list.size(); j++) {
                Activity a = list.get(i), b = list.get(j);
                if (a.getStartTime().isBefore(b.getEndTime()) && b.getStartTime().isBefore(a.getEndTime())) {
                    conflicts.add(new Conflict(a, b, "\"" + a.getTitle() + "\" overlaps with \"" + b.getTitle() + "\""));
                }
            }
        }
        return conflicts;
    }

    public RescheduleSuggestion suggestReschedule(Long userId, Long activityId, LocalDate date) {
        Activity activity = activityRepository.findByIdAndUserId(activityId, userId)
                .orElseThrow(() -> ApiException.notFound("Activity not found"));
        ZoneId zone = zone(userId);
        LocalDate today = LocalDate.now(zone);
        LocalTime now = LocalTime.now(zone);
        long duration = Duration.between(activity.getStartTime(), activity.getEndTime()).toMinutes();
        if (duration <= 0) duration = 30;
        LocalDate day = date != null ? date : today;

        for (int attempt = 0; attempt < 8; attempt++) {
            LocalDate candidateDate = day.plusDays(attempt);
            List<Activity> dayActivities = activitiesForDate(userId, candidateDate).stream()
                    .filter(a -> !Objects.equals(a.getId(), activity.getId()))
                    .sorted(Comparator.comparing(Activity::getStartTime)).toList();
            LocalTime windowStart = LocalTime.of(7, 0);
            LocalTime windowEnd = LocalTime.of(23, 0);
            LocalTime cursor = windowStart;
            if (candidateDate.equals(today) && now.isAfter(cursor)) {
                int add = (15 - (now.getMinute() % 15)) % 15;
                LocalTime rounded = now.plusMinutes(add).withSecond(0).withNano(0);
                if (rounded.isAfter(cursor)) cursor = rounded;
            }
            for (Activity other : dayActivities) {
                if (other.getEndTime().isBefore(cursor) || other.getEndTime().equals(cursor)) continue;
                if (!cursor.plusMinutes(duration).isAfter(other.getStartTime())) break;
                if (other.getEndTime().isAfter(cursor)) cursor = other.getEndTime();
            }
            if (!cursor.plusMinutes(duration).isAfter(windowEnd)) {
                LocalTime end = cursor.plusMinutes(duration);
                String msg = "Move \"" + activity.getTitle() + "\" to " + candidateDate + " at " + cursor + "–" + end + ".";
                return new RescheduleSuggestion(candidateDate, cursor, end, msg, true);
            }
        }
        return new RescheduleSuggestion(null, null, null, "No free slot found in the next 8 days between 07:00 and 23:00. Consider shortening the activity.", false);
    }

    public List<HistoryItem> history(Long userId, LocalDate from, LocalDate to) {
        ZoneId zone = zone(userId);
        LocalDate end = to != null ? to : LocalDate.now(zone);
        LocalDate start = from != null ? from : end.minusDays(30);
        Map<Long, Activity> activities = activityRepository.findByUserId(userId).stream()
                .collect(Collectors.toMap(Activity::getId, a -> a));
        return activityLogRepository.findByUserIdAndLogDateBetweenOrderByLogDateDesc(userId, start, end).stream()
                .map(log -> {
                    Activity a = activities.get(log.getActivityId());
                    return new HistoryItem(log.getId(), log.getLogDate(), log.getStatus(), log.getActivityId(),
                            a != null ? a.getTitle() : "Deleted activity", a != null ? a.getCategory() : null);
                }).toList();
    }
}
