package com.lifora.api.automation;

import com.lifora.api.academic.AcademicAssignment;
import com.lifora.api.academic.AcademicAssignmentRepository;
import com.lifora.api.academic.AcademicExam;
import com.lifora.api.academic.AcademicExamRepository;
import com.lifora.api.automation.AutomationSupport.Decision;
import com.lifora.api.common.ApiException;
import com.lifora.api.habit.HabitDtos.HabitOverview;
import com.lifora.api.habit.HabitService;
import com.lifora.api.notification.NotificationRepository;
import com.lifora.api.notification.NotificationService;
import com.lifora.api.reports.ReportsService;
import com.lifora.api.reports.ReportsService.Report;
import com.lifora.api.routine.RoutineDtos.Conflict;
import com.lifora.api.routine.RoutineDtos.TodayItem;
import com.lifora.api.routine.RoutineService;
import com.lifora.api.task.Task;
import com.lifora.api.task.TaskDtos.TaskCompletedEvent;
import com.lifora.api.task.TaskRepository;
import com.lifora.api.user.PreferenceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AutomationEngine {
    private final AutomationRuleRepository ruleRepository;
    private final AutomationExecutionRepository executionRepository;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;
    private final TaskRepository taskRepository;
    private final RoutineService routineService;
    private final HabitService habitService;
    private final AcademicExamRepository examRepository;
    private final AcademicAssignmentRepository assignmentRepository;
    private final ReportsService reportsService;
    private final PreferenceService preferenceService;

    private record ActionResult(String status, String message) {}

    private ZoneId zone(Long userId) {
        try {
            return ZoneId.of(preferenceService.getOrCreate(userId).getTimezone());
        } catch (Exception e) {
            return ZoneId.of("Asia/Dhaka");
        }
    }

    // ------------------------------------------------------------------ Scheduler

    @Scheduled(fixedDelayString = "${lifora.automation-poll-ms:30000}", initialDelayString = "${lifora.automation-initial-delay-ms:20000}")
    public void poll() {
        try {
            int ran = runDueRules();
            if (ran > 0) log.info("Automation poll executed {} rule(s)", ran);
        } catch (Exception e) {
            log.warn("Automation poll failed: {}", e.getClass().getSimpleName());
        }
    }

    public int runDueRules() {
        Instant now = Instant.now();
        List<AutomationRule> due = ruleRepository.findByEnabledTrueAndNextRunAtLessThanEqualOrderByNextRunAtAsc(now);
        int count = 0;
        for (AutomationRule rule : due) {
            Instant slot = rule.getNextRunAt();
            if (slot == null) continue;
            try {
                String dedup = "sched:" + slot.truncatedTo(ChronoUnit.MINUTES);
                execute(rule, dedup, "SCHEDULER", false, Map.of());
                count++;
            } catch (Exception e) {
                log.warn("Automation rule id={} failed: {}", rule.getId(), e.getClass().getSimpleName());
            }
            advance(rule, now);
        }
        return count;
    }

    private void advance(AutomationRule rule, Instant now) {
        rule.setLastRunAt(now);
        if (AutomationSupport.isScheduledTrigger(rule.getTriggerType()) && rule.getScheduleCron() != null && !rule.getScheduleCron().isBlank()) {
            try {
                rule.setNextRunAt(AutomationSupport.nextRun(rule.getScheduleCron(), rule.getTimezone(), now));
            } catch (Exception e) {
                rule.setNextRunAt(null);
                log.warn("Rule id={} has an invalid cron expression; it will not be scheduled again until fixed", rule.getId());
            }
        } else {
            rule.setNextRunAt(null);
        }
        ruleRepository.save(rule);
    }

    // ------------------------------------------------------------------ Events

    @TransactionalEventListener(fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onTaskCompleted(TaskCompletedEvent event) {
        try {
            List<AutomationRule> rules = ruleRepository.findByUserIdAndEnabledTrueAndTriggerType(event.userId(), "TASK_COMPLETED");
            for (AutomationRule rule : rules) {
                execute(rule, "event:task:" + event.taskId(), "EVENT", false, Map.of("title", event.title() == null ? "" : event.title()));
            }
        } catch (Exception e) {
            log.warn("Automation event handling failed: {}", e.getClass().getSimpleName());
        }
    }

    // ------------------------------------------------------------------ Execution

    public AutomationExecution runNow(Long userId, Long ruleId, boolean confirmed) {
        AutomationRule rule = ruleRepository.findByIdAndUserId(ruleId, userId)
                .orElseThrow(() -> ApiException.notFound("Automation rule not found"));
        if ("L4".equalsIgnoreCase(rule.getPermissionLevel()) && !confirmed) {
            throw ApiException.badRequest("This rule is level L4 (sensitive). Explicit confirmation is required to run it.");
        }
        String dedup = "manual:" + Instant.now().toEpochMilli() + ":" + ruleId;
        AutomationExecution execution = execute(rule, dedup, "MANUAL", confirmed, Map.of());
        rule.setLastRunAt(Instant.now());
        ruleRepository.save(rule);
        return execution;
    }

    public AutomationExecution execute(AutomationRule rule, String dedupKey, String triggerSource, boolean confirmed, Map<String, String> vars) {
        String key = dedupKey.length() > 180 ? dedupKey.substring(0, 180) : dedupKey;
        if (executionRepository.existsByRuleIdAndDedupKey(rule.getId(), key)) return null;

        Decision decision = AutomationSupport.checkPermission(rule.getPermissionLevel(), rule.getActionType());
        ActionResult result;
        if (decision == Decision.DENY) {
            result = new ActionResult("SKIPPED", "Blocked by permission policy: level " + rule.getPermissionLevel()
                    + " is not allowed to perform " + rule.getActionType() + ". Raise the rule level to L2 or higher.");
        } else if (decision == Decision.REQUIRES_CONFIRMATION && !confirmed) {
            result = new ActionResult("PENDING_CONFIRMATION", "Level L4 rule requires explicit confirmation before running.");
        } else {
            try {
                result = perform(rule, vars);
            } catch (Exception e) {
                log.warn("Automation rule id={} action {} failed: {}", rule.getId(), rule.getActionType(), e.getClass().getSimpleName());
                result = new ActionResult("FAILED", "Action failed: " + e.getClass().getSimpleName()
                        + (e.getMessage() != null ? " — " + e.getMessage() : ""));
            }
        }

        AutomationExecution execution = new AutomationExecution();
        execution.setUserId(rule.getUserId());
        execution.setRuleId(rule.getId());
        execution.setExecutedAt(Instant.now());
        execution.setTriggerSource(triggerSource);
        execution.setDedupKey(key);
        execution.setStatus(result.status());
        execution.setResultMessage(truncate(result.message(), 600));
        try {
            return executionRepository.saveAndFlush(execution);
        } catch (DataIntegrityViolationException duplicate) {
            return null;
        }
    }

    private ActionResult perform(AutomationRule rule, Map<String, String> vars) {
        Long uid = rule.getUserId();
        ZoneId zone = zone(uid);
        LocalDate today = LocalDate.now(zone);
        Map<String, Object> cfg = rule.getActionConfig() == null ? Map.of() : rule.getActionConfig();
        String action = rule.getActionType() == null ? "" : rule.getActionType().toUpperCase(Locale.ROOT);
        DateTimeFormatter pretty = DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.ENGLISH);

        return switch (action) {
            case "DAILY_BRIEFING" -> dailyBriefing(rule, uid, today, pretty, vars);
            case "CREATE_NOTIFICATION" -> createNotification(rule, uid, cfg, vars);
            case "OVERDUE_TASK_ALERT" -> overdueTaskAlert(rule, uid, today, zone);
            case "DEADLINE_ALERT" -> deadlineAlert(rule, uid, today, zone, pretty);
            case "CONFLICT_ALERT" -> conflictAlert(rule, uid, today, pretty);
            case "DAILY_SUMMARY" -> dailySummary(rule, uid, today, pretty);
            case "WEEKLY_REPORT" -> weeklyReport(rule, uid, today, pretty);
            case "CREATE_TASK" -> createTask(rule, uid, today, cfg, vars);
            case "MARK_MISSED" -> new ActionResult("SKIPPED", "MARK_MISSED is informational only: LIFORA never silently changes task status. Overdue tasks are reported through alerts instead.");
            default -> new ActionResult("SKIPPED", "Unsupported action type: " + action);
        };
    }

    private ActionResult dailyBriefing(AutomationRule rule, Long uid, LocalDate today, DateTimeFormatter pretty, Map<String, String> vars) {
        List<TodayItem> items = routineService.today(uid, today);
        long done = items.stream().filter(i -> "COMPLETED".equals(i.status())).count();
        List<Task> tasks = taskRepository.findByUserId(uid);
        long dueToday = tasks.stream().filter(t -> open(t) && today.equals(t.getDueDate())).count();
        long overdue = tasks.stream().filter(t -> open(t) && t.getDueDate() != null && t.getDueDate().isBefore(today)).count();
        List<HabitOverview> habits = habitService.overview(uid, null, null);
        long habitsDone = habits.stream().filter(HabitOverview::todayCompleted).count();
        long exams = examRepository.findByUserId(uid).stream()
                .filter(e -> e.getExamDate() != null && !e.getExamDate().isBefore(today) && !e.getExamDate().isAfter(today.plusDays(7)) && !"COMPLETED".equals(e.getStatus())).count();

        StringBuilder msg = new StringBuilder("Good morning");
        if (vars != null && vars.get("name") != null && !vars.get("name").isBlank()) msg.append(", ").append(vars.get("name"));
        msg.append("! Today: ").append(items.size()).append(" routine item").append(items.size() == 1 ? "" : "s")
                .append(" (").append(done).append(" done), ").append(dueToday).append(" task").append(dueToday == 1 ? "" : "s").append(" due today, ")
                .append(overdue).append(" overdue, ").append(habitsDone).append("/").append(habits.size()).append(" habits done");
        if (exams > 0) msg.append(", ").append(exams).append(" exam").append(exams == 1 ? "" : "s").append(" within 7 days");
        msg.append(".");
        String title = "Daily briefing · " + today.format(pretty);
        notificationService.createNow(uid, title, msg.toString(), "BRIEFING", overdue > 0 ? "HIGH" : "NORMAL", "/dashboard", "AUTOMATION", "rule:" + rule.getId());
        return new ActionResult("SUCCESS", "Briefing created. " + msg);
    }

    private ActionResult createNotification(AutomationRule rule, Long uid, Map<String, Object> cfg, Map<String, String> vars) {
        String title = format(str(cfg.get("title"), "Reminder"), vars);
        String message = format(str(cfg.get("message"), title), vars);
        String actionUrl = str(cfg.get("actionUrl"), "/notifications");
        String priority = str(cfg.get("priority"), "NORMAL").toUpperCase(Locale.ROOT);
        if (!Set.of("LOW", "NORMAL", "HIGH", "URGENT").contains(priority)) priority = "NORMAL";
        notificationService.createNow(uid, title, message, "REMINDER", priority, actionUrl, "AUTOMATION", "rule:" + rule.getId());
        return new ActionResult("SUCCESS", "Notification created: " + title);
    }

    private ActionResult overdueTaskAlert(AutomationRule rule, Long uid, LocalDate today, ZoneId zone) {
        List<Task> overdue = taskRepository.findByUserId(uid).stream()
                .filter(t -> open(t) && t.getDueDate() != null && t.getDueDate().isBefore(today))
                .sorted(Comparator.comparing(Task::getDueDate)).toList();
        if (overdue.isEmpty()) return new ActionResult("SKIPPED", "No overdue tasks.");
        String ids = overdue.stream().map(t -> String.valueOf(t.getId())).sorted().collect(Collectors.joining(","));
        String ref = "rule:" + rule.getId() + ":" + today + ":" + shortHash(ids);
        if (notificationRepository.existsByUserIdAndSourceAndSourceRef(uid, "AUTOMATION", ref)) {
            return new ActionResult("SKIPPED", "Overdue alert already sent for this task set today.");
        }
        StringBuilder msg = new StringBuilder("You have ").append(overdue.size()).append(" overdue task").append(overdue.size() == 1 ? "" : "s").append(": ");
        msg.append(overdue.stream().limit(5).map(t -> "\"" + t.getTitle() + "\" (due " + t.getDueDate() + ")").collect(Collectors.joining(", ")));
        if (overdue.size() > 5) msg.append(" and ").append(overdue.size() - 5).append(" more");
        msg.append(". Reschedule or complete them to stay on track.");
        notificationService.createNow(uid, "Overdue tasks need attention", msg.toString(), "ALERT", "HIGH", "/tasks?filter=overdue", "AUTOMATION", ref);
        return new ActionResult("SUCCESS", "Overdue alert created for " + overdue.size() + " task(s).");
    }

    private ActionResult deadlineAlert(AutomationRule rule, Long uid, LocalDate today, ZoneId zone, DateTimeFormatter pretty) {
        LocalDate horizon = today.plusDays(3);
        List<String> items = new ArrayList<>();
        boolean urgent = false;
        for (Task t : taskRepository.findByUserId(uid)) {
            if (open(t) && t.getDueDate() != null && !t.getDueDate().isBefore(today) && !t.getDueDate().isAfter(today.plusDays(1))) {
                items.add("Task \"" + t.getTitle() + "\" due " + (t.getDueDate().equals(today) ? "today" : "tomorrow"));
                if (t.getDueDate().equals(today)) urgent = true;
            }
        }
        for (AcademicExam e : examRepository.findByUserId(uid)) {
            if (e.getExamDate() != null && !"COMPLETED".equals(e.getStatus()) && !e.getExamDate().isBefore(today) && !e.getExamDate().isAfter(horizon)) {
                long in = ChronoUnit.DAYS.between(today, e.getExamDate());
                items.add("Exam \"" + e.getTitle() + "\" in " + in + " day" + (in == 1 ? "" : "s"));
                if (in <= 1) urgent = true;
            }
        }
        for (AcademicAssignment a : assignmentRepository.findByUserId(uid)) {
            if (a.getDueDate() != null && !"SUBMITTED".equals(a.getStatus()) && !"GRADED".equals(a.getStatus())
                    && !a.getDueDate().isBefore(today) && !a.getDueDate().isAfter(horizon)) {
                long in = ChronoUnit.DAYS.between(today, a.getDueDate());
                items.add("Assignment \"" + a.getTitle() + "\" due " + (in == 0 ? "today" : "in " + in + " day" + (in == 1 ? "" : "s")));
                if (in <= 1) urgent = true;
            }
        }
        if (items.isEmpty()) return new ActionResult("SKIPPED", "No deadlines in the next 3 days.");
        String ref = "rule:" + rule.getId() + ":" + today + ":" + shortHash(String.join("|", items));
        if (notificationRepository.existsByUserIdAndSourceAndSourceRef(uid, "AUTOMATION", ref)) {
            return new ActionResult("SKIPPED", "Deadline alert already sent for these deadlines.");
        }
        String message = "Upcoming deadlines: " + String.join("; ", items.stream().limit(6).toList()) + (items.size() > 6 ? "; and " + (items.size() - 6) + " more." : ".");
        notificationService.createNow(uid, "Upcoming deadlines", message, "ALERT", urgent ? "HIGH" : "NORMAL", "/calendar", "AUTOMATION", ref);
        return new ActionResult("SUCCESS", "Deadline alert created with " + items.size() + " item(s).");
    }

    private ActionResult conflictAlert(AutomationRule rule, Long uid, LocalDate today, DateTimeFormatter pretty) {
        List<Conflict> conflicts = routineService.conflicts(uid, today);
        if (conflicts.isEmpty()) return new ActionResult("SKIPPED", "No schedule conflicts today.");
        String ref = "rule:" + rule.getId() + ":" + today + ":" + shortHash(conflicts.stream().map(Conflict::message).collect(Collectors.joining("|")));
        if (notificationRepository.existsByUserIdAndSourceAndSourceRef(uid, "AUTOMATION", ref)) {
            return new ActionResult("SKIPPED", "Conflict alert already sent for today's conflicts.");
        }
        String message = "Schedule conflicts detected for " + today.format(pretty) + ": "
                + conflicts.stream().limit(4).map(Conflict::message).collect(Collectors.joining("; "))
                + ". Open Daily Routine to review and reschedule.";
        notificationService.createNow(uid, "Schedule conflicts detected", message, "ALERT", "HIGH", "/routine", "AUTOMATION", ref);
        return new ActionResult("SUCCESS", "Conflict alert created for " + conflicts.size() + " conflict(s).");
    }

    private ActionResult dailySummary(AutomationRule rule, Long uid, LocalDate today, DateTimeFormatter pretty) {
        Report r = reportsService.daily(uid, today);
        String ref = "rule:" + rule.getId() + ":daily:" + today;
        if (notificationRepository.existsByUserIdAndSourceAndSourceRef(uid, "AUTOMATION", ref)) {
            return new ActionResult("SKIPPED", "Daily summary already created for today.");
        }
        String message = "Today at a glance — Tasks completed: " + r.tasks().completed()
                + "; habits logged: " + r.habits().completedLogs()
                + "; routine: " + r.routine().completed() + "/" + r.routine().planned() + " (" + r.routine().adherencePct() + "%)"
                + "; study: " + r.study().studyMinutes() + " min"
                + "; focus: " + r.study().focusMinutes() + " min"
                + "; workouts: " + r.health().workoutsCompleted()
                + ". " + (r.insights().isEmpty() ? "" : r.insights().get(0));
        notificationService.createNow(uid, "Daily summary · " + today.format(pretty), message, "SUMMARY", "NORMAL", "/reports", "AUTOMATION", ref);
        return new ActionResult("SUCCESS", "Daily summary created.");
    }

    private ActionResult weeklyReport(AutomationRule rule, Long uid, LocalDate today, DateTimeFormatter pretty) {
        Report r = reportsService.weekly(uid, today);
        String ref = "rule:" + rule.getId() + ":week:" + r.from() + ":" + r.to();
        if (notificationRepository.existsByUserIdAndSourceAndSourceRef(uid, "AUTOMATION", ref)) {
            return new ActionResult("SKIPPED", "Weekly report already created for this period.");
        }
        String highlights = r.highlights().stream().limit(3).collect(Collectors.joining(" "));
        String insights = r.insights().stream().limit(2).collect(Collectors.joining(" "));
        String message = "Week of " + r.from().format(pretty) + " – " + r.to().format(pretty) + ": "
                + "tasks completed " + r.tasks().completed() + ", habit consistency " + r.habits().consistencyPct() + "%, "
                + "routine adherence " + r.routine().adherencePct() + "%, study " + r.study().studyMinutes() + " min, "
                + "workouts " + r.health().workoutsCompleted() + ". " + highlights + (insights.isEmpty() ? "" : " " + insights);
        notificationService.createNow(uid, "Weekly report · " + r.from().format(pretty) + " – " + r.to().format(pretty),
                message, "REPORT", "NORMAL", "/reports", "AUTOMATION", ref);
        return new ActionResult("SUCCESS", "Weekly report created.");
    }

    private ActionResult createTask(AutomationRule rule, Long uid, LocalDate today, Map<String, Object> cfg, Map<String, String> vars) {
        String title = format(str(cfg.get("title"), "Planned task"), vars);
        if (title.isBlank()) return new ActionResult("SKIPPED", "Task title is empty.");
        int dueInDays = 0;
        Object d = cfg.get("dueInDays");
        if (d instanceof Number n) dueInDays = Math.max(0, Math.min(365, n.intValue()));
        else if (d != null) {
            try { dueInDays = Math.max(0, Math.min(365, Integer.parseInt(String.valueOf(d).trim()))); } catch (NumberFormatException ignored) {}
        }
        Task task = new Task();
        task.setUserId(uid);
        task.setTitle(truncate(title, 200));
        task.setDescription(str(cfg.get("description"), null));
        String priority = str(cfg.get("priority"), "MEDIUM").toUpperCase(Locale.ROOT);
        task.setPriority(Set.of("LOW", "MEDIUM", "HIGH", "URGENT").contains(priority) ? priority : "MEDIUM");
        task.setStatus("TODO");
        task.setCategory(str(cfg.get("category"), "Automation"));
        task.setDueDate(today.plusDays(dueInDays));
        taskRepository.save(task);
        return new ActionResult("SUCCESS", "Task created: " + task.getTitle() + " (due " + task.getDueDate() + ").");
    }

    // ------------------------------------------------------------------ Helpers

    private boolean open(Task t) {
        String s = t.getStatus() == null ? "TODO" : t.getStatus().toUpperCase(Locale.ROOT);
        return !"DONE".equals(s) && !"CANCELLED".equals(s);
    }

    private String str(Object o, String fallback) {
        if (o == null) return fallback;
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? fallback : s;
    }

    private String format(String template, Map<String, String> vars) {
        if (template == null) return "";
        String out = template;
        if (vars != null) {
            for (Map.Entry<String, String> e : vars.entrySet()) {
                out = out.replace("{" + e.getKey() + "}", e.getValue() == null ? "" : e.getValue());
            }
        }
        return out.replace("{date}", LocalDate.now().toString());
    }

    private String shortHash(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", digest[i]));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
