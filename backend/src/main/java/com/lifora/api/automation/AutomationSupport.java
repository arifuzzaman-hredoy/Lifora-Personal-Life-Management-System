package com.lifora.api.automation;

import com.lifora.api.common.ApiException;
import org.springframework.scheduling.support.CronExpression;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;
import java.util.Set;

/**
 * Shared helpers for automation rules: cron evaluation and permission policy.
 */
public final class AutomationSupport {
    private AutomationSupport() {}

    /** Trigger types that are evaluated on schedule. */
    public static final Set<String> TRIGGER_TYPES = Set.of(
            "SCHEDULED", "OVERDUE_TASKS", "DEADLINE_ALERTS", "CONFLICT_CHECK",
            "DAILY_SUMMARY", "WEEKLY_REPORT", "TASK_COMPLETED");

    public static final Set<String> ACTION_TYPES = Set.of(
            "CREATE_NOTIFICATION", "CREATE_TASK", "MARK_MISSED",
            "DAILY_BRIEFING", "OVERDUE_TASK_ALERT", "DEADLINE_ALERT", "CONFLICT_ALERT",
            "DAILY_SUMMARY", "WEEKLY_REPORT");

    /** Actions that only read data and write a recommendation/notification. */
    private static final Set<String> READ_ONLY_ACTIONS = Set.of(
            "DAILY_BRIEFING", "OVERDUE_TASK_ALERT", "DEADLINE_ALERT", "CONFLICT_ALERT",
            "DAILY_SUMMARY", "WEEKLY_REPORT", "CREATE_NOTIFICATION");

    /** Actions that create or modify records on the user's behalf. */
    private static final Set<String> WRITE_ACTIONS = Set.of("CREATE_TASK", "MARK_MISSED");

    public static CronExpression parseCron(String cron) {
        if (cron == null || cron.isBlank()) throw ApiException.badRequest("scheduleCron is required for scheduled rules");
        try {
            return CronExpression.parse(cron.trim());
        } catch (Exception e) {
            throw ApiException.badRequest("Invalid cron expression. Use 6 fields: second minute hour day month weekday (e.g. 0 0 7 * * *)");
        }
    }

    public static Instant nextRun(String cron, String timezone, Instant from) {
        CronExpression expression = parseCron(cron);
        return nextRun(expression, timezone, from);
    }

    public static Instant nextRun(CronExpression expression, String timezone, Instant from) {
        ZoneId zone;
        try {
            zone = ZoneId.of(timezone == null || timezone.isBlank() ? "Asia/Dhaka" : timezone);
        } catch (Exception e) {
            zone = ZoneId.of("Asia/Dhaka");
        }
        ZonedDateTime base = from.atZone(zone);
        ZonedDateTime next = expression.next(base);
        return next == null ? null : next.toInstant();
    }

    public static boolean isScheduledTrigger(String triggerType) {
        return triggerType != null && !"TASK_COMPLETED".equalsIgnoreCase(triggerType);
    }

    /**
     * Permission policy:
     *  L0 read-only: nothing may be executed automatically.
     *  L1 analyze/recommend: read-only notification/report actions allowed.
     *  L2 create/modify tasks: read-only actions + create task/mark missed allowed.
     *  L3 execute approved automations: all actions allowed (user created/enabled the rule explicitly).
     *  L4 sensitive operations: require explicit confirmation for every run; the scheduler never
     *     executes L4 rules silently, they are recorded as pending confirmation.
     */
    public static Decision checkPermission(String level, String actionType) {
        String lvl = level == null ? "L2" : level.trim().toUpperCase(Locale.ROOT);
        String action = actionType == null ? "" : actionType.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("L0", "L1", "L2", "L3", "L4").contains(lvl)) {
            return Decision.DENY;
        }
        if ("L4".equals(lvl)) {
            // Only the explicit "run now with confirmation" path can execute L4 rules.
            return Decision.REQUIRES_CONFIRMATION;
        }
        if (!READ_ONLY_ACTIONS.contains(action) && !WRITE_ACTIONS.contains(action)) {
            return Decision.DENY;
        }
        return switch (lvl) {
            case "L0" -> Decision.DENY;
            case "L1" -> READ_ONLY_ACTIONS.contains(action) ? Decision.ALLOW : Decision.DENY;
            case "L2", "L3" -> Decision.ALLOW;
            default -> Decision.DENY;
        };
    }

    public enum Decision { ALLOW, DENY, REQUIRES_CONFIRMATION }
}
