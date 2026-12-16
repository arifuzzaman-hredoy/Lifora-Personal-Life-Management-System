package com.lifora.api.notification;

import com.lifora.api.task.Task;
import com.lifora.api.task.TaskRepository;
import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.UserPreference;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.*;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Persistent background jobs: notification delivery and task reminder generation.
 * Both are idempotent so they are safe to run on every poll tick and across restarts.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledJobs {
    private final NotificationDeliveryService deliveryService;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;
    private final TaskRepository taskRepository;
    private final PreferenceService preferenceService;

    @Scheduled(fixedDelayString = "${lifora.notification-poll-ms:20000}", initialDelayString = "${lifora.notification-initial-delay-ms:12000}")
    public void deliverDueNotifications() {
        try {
            int processed = deliveryService.processDue();
            if (processed > 0) log.info("Notification poll processed {} due notification(s)", processed);
        } catch (Exception e) {
            log.warn("Notification delivery poll failed: {}", e.getClass().getSimpleName());
        }
    }

    @Scheduled(fixedDelay = 60000, initialDelayString = "${lifora.reminder-initial-delay-ms:25000}")
    public void generateTaskReminders() {
        try {
            Instant now = Instant.now();
            Map<Long, ZoneId> zones = new HashMap<>();
            List<Task> tasks = taskRepository.findAll();
            int created = 0;
            for (Task task : tasks) {
                if (task.getDueDate() == null || task.getDueTime() == null) continue;
                if (task.getReminderMinutes() == null || task.getReminderMinutes() < 0) continue;
                String status = task.getStatus() == null ? "TODO" : task.getStatus().toUpperCase(Locale.ROOT);
                if ("DONE".equals(status) || "CANCELLED".equals(status)) continue;
                ZoneId zone = zones.computeIfAbsent(task.getUserId(), uid -> {
                    try { return ZoneId.of(preferenceService.getOrCreate(uid).getTimezone()); } catch (Exception e) { return ZoneId.of("Asia/Dhaka"); }
                });
                Instant due = LocalDate.of(task.getDueDate().getYear(), task.getDueDate().getMonthValue(), task.getDueDate().getDayOfMonth())
                        .atTime(task.getDueTime()).atZone(zone).toInstant();
                Instant remindAt = due.minus(java.time.Duration.ofMinutes(task.getReminderMinutes()));
                if (now.isBefore(remindAt) || now.isAfter(due.plusSeconds(30))) continue;
                String ref = task.getId() + ":" + task.getDueDate() + ":" + task.getDueTime();
                if (notificationRepository.existsByUserIdAndSourceAndSourceRef(task.getUserId(), "TASK_REMINDER", ref)) continue;
                String title = task.getReminderMinutes() == 0 ? "Task due now" : "Task due soon";
                String message = "\"" + task.getTitle() + "\" is due at " + task.getDueTime() + " (" + task.getDueDate() + ").";
                String priority = "HIGH".equals(task.getPriority()) || "URGENT".equals(task.getPriority()) ? "HIGH" : "NORMAL";
                notificationService.create(task.getUserId(), title, message, "REMINDER", priority, "/tasks?highlight=" + task.getId(),
                        null, "TASK_REMINDER", ref, false);
                created++;
            }
            if (created > 0) log.info("Task reminder job created {} reminder notification(s)", created);
        } catch (Exception e) {
            log.warn("Task reminder job failed: {}", e.getClass().getSimpleName());
        }
    }
}
