package com.lifora.api.user;

import com.lifora.api.automation.AutomationRule;
import com.lifora.api.automation.AutomationRuleRepository;
import com.lifora.api.automation.AutomationSupport;
import com.lifora.api.care.PersonalCareTask;
import com.lifora.api.care.PersonalCareTaskRepository;
import com.lifora.api.finance.FinanceCategory;
import com.lifora.api.finance.FinanceCategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Creates sensible, generic starting data for a new account. No personal records are invented.
 */
@Service
@RequiredArgsConstructor
public class OnboardingService {
    private final FinanceCategoryRepository categoryRepository;
    private final PersonalCareTaskRepository careTaskRepository;
    private final AutomationRuleRepository automationRuleRepository;

    @Transactional
    public void seedDefaults(Long userId, String timezone) {
        seedFinanceCategories(userId);
        seedPersonalCare(userId);
        seedAutomationRules(userId, timezone);
    }

    private void seedFinanceCategories(Long userId) {
        String[][] cats = {
                {"Food & Dining", "EXPENSE"}, {"Transport", "EXPENSE"}, {"Education", "EXPENSE"},
                {"Health", "EXPENSE"}, {"Bills & Utilities", "EXPENSE"}, {"Shopping", "EXPENSE"},
                {"Family", "EXPENSE"}, {"Entertainment", "EXPENSE"}, {"Other Expense", "EXPENSE"},
                {"Salary", "INCOME"}, {"Freelance", "INCOME"}, {"Gift", "INCOME"}, {"Other Income", "INCOME"}
        };
        List<FinanceCategory> list = new ArrayList<>();
        for (String[] c : cats) {
            FinanceCategory cat = new FinanceCategory();
            cat.setUserId(userId);
            cat.setName(c[0]);
            cat.setType(c[1]);
            list.add(cat);
        }
        categoryRepository.saveAll(list);
    }

    private void seedPersonalCare(Long userId) {
        Object[][] tasks = {
                {"Brush teeth (morning)", "BRUSHING", "DAILY", "07:00", "1,2,3,4,5,6,7"},
                {"Brush teeth (night)", "BRUSHING", "DAILY", "22:00", "1,2,3,4,5,6,7"},
                {"Bathing", "BATHING", "DAILY", "07:30", "1,2,3,4,5,6,7"},
                {"Skincare routine", "SKINCARE", "DAILY", "21:30", "1,2,3,4,5,6,7"},
                {"Hair care", "HAIR", "WEEKLY", "10:00", "6"},
                {"Nail care", "NAIL", "WEEKLY", "10:30", "6"},
                {"Laundry", "LAUNDRY", "WEEKLY", "11:00", "5"},
                {"Room cleaning", "CLEANING", "WEEKLY", "09:00", "6"},
                {"Change bedsheets", "BEDSHEET", "WEEKLY", "09:30", "6"}
        };
        List<PersonalCareTask> list = new ArrayList<>();
        for (Object[] t : tasks) {
            PersonalCareTask task = new PersonalCareTask();
            task.setUserId(userId);
            task.setTitle((String) t[0]);
            task.setCategory((String) t[1]);
            task.setFrequency((String) t[2]);
            task.setPreferredTime(java.time.LocalTime.parse((String) t[3]));
            task.setDaysOfWeek((String) t[4]);
            task.setActive(true);
            list.add(task);
        }
        careTaskRepository.saveAll(list);
    }

    private void seedAutomationRules(Long userId, String timezone) {
        String tz = (timezone == null || timezone.isBlank()) ? "Asia/Dhaka" : timezone;
        List<AutomationRule> rules = new ArrayList<>();

        rules.add(rule(userId, "Morning briefing", "Daily overview of today's schedule and priorities.",
                "SCHEDULED", "DAILY_BRIEFING", "0 0 7 * * *", "L2", tz, Map.of(), Map.of()));
        rules.add(rule(userId, "Breakfast reminder", "Reminder to log breakfast and hydrate.",
                "SCHEDULED", "CREATE_NOTIFICATION", "0 0 8 * * *", "L2", tz,
                Map.of(), Map.of("title", "Breakfast time", "message", "Log your breakfast and drink a glass of water to start the day well.", "actionUrl", "/health", "priority", "NORMAL")));
        rules.add(rule(userId, "Lunch reminder", "Reminder to log lunch.",
                "SCHEDULED", "CREATE_NOTIFICATION", "0 30 13 * * *", "L2", tz,
                Map.of(), Map.of("title", "Lunch time", "message", "Time for lunch. Log your meal so your nutrition history stays accurate.", "actionUrl", "/health", "priority", "NORMAL")));
        rules.add(rule(userId, "Dinner reminder", "Reminder to log dinner.",
                "SCHEDULED", "CREATE_NOTIFICATION", "0 30 20 * * *", "L2", tz,
                Map.of(), Map.of("title", "Dinner time", "message", "Log your dinner and prepare for a consistent sleep schedule.", "actionUrl", "/health", "priority", "NORMAL")));
        rules.add(rule(userId, "Exercise reminder", "Reminder for today's workout or movement.",
                "SCHEDULED", "CREATE_NOTIFICATION", "0 30 17 * * *", "L2", tz,
                Map.of(), Map.of("title", "Time to move", "message", "Check today's workout plan and complete your exercise session.", "actionUrl", "/health", "priority", "NORMAL")));
        rules.add(rule(userId, "Study reminder", "Evening reminder for study sessions.",
                "SCHEDULED", "CREATE_NOTIFICATION", "0 0 19 * * *", "L2", tz,
                Map.of(), Map.of("title", "Study block", "message", "Review today's study plan and log a focused study session.", "actionUrl", "/academics", "priority", "NORMAL")));
        rules.add(rule(userId, "Overdue task alert", "Checks for overdue tasks every morning and evening.",
                "OVERDUE_TASKS", "OVERDUE_TASK_ALERT", "0 0 9,18 * * *", "L2", tz, Map.of(), Map.of()));
        rules.add(rule(userId, "Upcoming deadline alert", "Alerts about tasks, assignments and exams due soon.",
                "DEADLINE_ALERTS", "DEADLINE_ALERT", "0 0 8,20 * * *", "L2", tz, Map.of(), Map.of()));
        rules.add(rule(userId, "Schedule conflict check", "Detects overlapping activities in today's routine.",
                "CONFLICT_CHECK", "CONFLICT_ALERT", "0 30 6 * * *", "L2", tz, Map.of("daysAhead", 0), Map.of()));
        rules.add(rule(userId, "Daily summary", "End-of-day performance summary based on your real records.",
                "DAILY_SUMMARY", "DAILY_SUMMARY", "0 30 21 * * *", "L2", tz, Map.of(), Map.of()));
        rules.add(rule(userId, "Weekly performance report", "Weekly report every Sunday evening.",
                "WEEKLY_REPORT", "WEEKLY_REPORT", "0 0 20 * * SUN", "L2", tz, Map.of(), Map.of()));

        automationRuleRepository.saveAll(rules);
    }

    private AutomationRule rule(Long userId, String name, String description, String triggerType, String actionType,
                                String cron, String level, String timezone, Map<String, Object> triggerConfig,
                                Map<String, Object> actionConfig) {
        AutomationRule r = new AutomationRule();
        r.setUserId(userId);
        r.setName(name);
        r.setDescription(description);
        r.setTriggerType(triggerType);
        r.setTriggerConfig(new LinkedHashMap<>(triggerConfig));
        r.setActionType(actionType);
        r.setActionConfig(new LinkedHashMap<>(actionConfig));
        r.setScheduleCron(cron);
        r.setTimezone(timezone);
        r.setPermissionLevel(level);
        r.setEnabled(true);
        Instant next = AutomationSupport.nextRun(cron, timezone, Instant.now());
        r.setNextRunAt(next);
        return r;
    }
}
