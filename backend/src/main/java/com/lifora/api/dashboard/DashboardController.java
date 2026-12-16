package com.lifora.api.dashboard;

import com.lifora.api.academic.AcademicDtos.AcademicsOverview;
import com.lifora.api.academic.AcademicsOverviewController;
import com.lifora.api.automation.AutomationExecutionRepository;
import com.lifora.api.automation.AutomationRuleRepository;
import com.lifora.api.career.*;
import com.lifora.api.common.ApiException;
import com.lifora.api.english.EnglishOverviewController;
import com.lifora.api.finance.FinanceDtos.FinanceSummary;
import com.lifora.api.finance.FinanceSummaryService;
import com.lifora.api.goal.Goal;
import com.lifora.api.goal.GoalRepository;
import com.lifora.api.habit.HabitDtos.HabitOverview;
import com.lifora.api.habit.HabitService;
import com.lifora.api.health.HealthDtos.HealthOverview;
import com.lifora.api.health.HealthOverviewController;
import com.lifora.api.notification.Notification;
import com.lifora.api.notification.NotificationRepository;
import com.lifora.api.reports.ReportsService;
import com.lifora.api.reports.ReportsService.Report;
import com.lifora.api.routine.RoutineDtos.Conflict;
import com.lifora.api.routine.RoutineDtos.TodayItem;
import com.lifora.api.routine.RoutineService;
import com.lifora.api.security.AuthUser;
import com.lifora.api.social.SocialCommitmentController;
import com.lifora.api.social.SocialCommitmentController.UpcomingSocial;
import com.lifora.api.task.Task;
import com.lifora.api.task.TaskDtos.TaskSummary;
import com.lifora.api.task.TaskRepository;
import com.lifora.api.task.TaskWorkflowService;
import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.User;
import com.lifora.api.user.UserPreference;
import com.lifora.api.user.UserRepository;
import com.lifora.api.wellness.FocusSession;
import com.lifora.api.wellness.FocusSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
public class DashboardController {
    private final UserRepository userRepository;
    private final PreferenceService preferenceService;
    private final RoutineService routineService;
    private final TaskRepository taskRepository;
    private final TaskWorkflowService taskWorkflowService;
    private final HabitService habitService;
    private final HealthOverviewController healthOverviewController;
    private final AcademicsOverviewController academicsOverviewController;
    private final FinanceSummaryService financeSummaryService;
    private final EnglishOverviewController englishOverviewController;
    private final ReportsService reportsService;
    private final GoalRepository goalRepository;
    private final CareerGoalRepository careerGoalRepository;
    private final CareerSkillRepository careerSkillRepository;
    private final CareerProjectRepository careerProjectRepository;
    private final JobApplicationRepository jobApplicationRepository;
    private final NotificationRepository notificationRepository;
    private final SocialCommitmentController socialCommitmentController;
    private final AutomationRuleRepository automationRuleRepository;
    private final AutomationExecutionRepository automationExecutionRepository;
    private final FocusSessionRepository focusSessionRepository;

    @GetMapping
    public Map<String, Object> dashboard(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                         @AuthenticationPrincipal AuthUser auth) {
        User user = userRepository.findById(auth.id()).orElseThrow(() -> ApiException.unauthorized("Account no longer exists"));
        UserPreference pref = preferenceService.getOrCreate(auth.id());
        ZoneId zone;
        try { zone = ZoneId.of(pref.getTimezone()); } catch (Exception e) { zone = ZoneId.of("Asia/Dhaka"); }
        LocalDate target = date != null ? date : LocalDate.now(zone);
        Long uid = auth.id();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("generatedAt", java.time.Instant.now().toString());
        out.put("date", target.toString());
        out.put("timezone", zone.getId());
        String fullName = user.getFullName() == null ? "there" : user.getFullName();
        String firstName = fullName.contains(" ") ? fullName.substring(0, fullName.indexOf(' ')) : fullName;
        int hour = LocalTime.now(zone).getHour();
        String partOfDay = hour < 12 ? "morning" : (hour < 17 ? "afternoon" : (hour < 21 ? "evening" : "night"));
        Map<String, Object> greeting = new LinkedHashMap<>();
        greeting.put("name", firstName);
        greeting.put("fullName", fullName);
        greeting.put("partOfDay", partOfDay);
        greeting.put("message", "Good " + partOfDay + ", " + firstName);
        out.put("greeting", greeting);
        out.put("widgets", pref.getDashboardWidgets() == null || pref.getDashboardWidgets().isEmpty() ? UserPreference.defaultWidgets() : pref.getDashboardWidgets());

        List<TodayItem> todays = routineService.today(uid, target);
        List<Conflict> conflicts = routineService.conflicts(uid, target);
        out.put("todayRoutine", todays);
        out.put("conflicts", conflicts);

        TaskSummary taskSummary = taskWorkflowService.summary(uid);
        List<Task> tasks = taskRepository.findByUserId(uid);
        List<Task> dueToday = tasks.stream().filter(t -> open(t) && target.equals(t.getDueDate()))
                .sorted(Comparator.comparing((Task t) -> t.getDueTime() == null ? LocalTime.MAX : t.getDueTime())).limit(12).toList();
        List<Task> overdue = tasks.stream().filter(t -> open(t) && t.getDueDate() != null && t.getDueDate().isBefore(target))
                .sorted(Comparator.comparing(Task::getDueDate)).limit(12).toList();
        out.put("taskSummary", taskSummary);
        out.put("tasksDueToday", dueToday);
        out.put("tasksOverdue", overdue);

        List<HabitOverview> habits = habitService.overview(uid, null, null);
        out.put("habits", habits);

        Report summary = reportsService.daily(uid, target);
        out.put("summary", summary);

        out.put("health", healthOverviewController.overview(target, auth));
        AcademicsOverview academics = academicsOverviewController.overview(auth);
        out.put("academics", academics);

        Map<String, Object> career = new LinkedHashMap<>();
        career.put("activeGoals", careerGoalRepository.findByUserId(uid).stream().filter(g -> "ACTIVE".equals(g.getStatus())).count());
        career.put("skills", careerSkillRepository.findByUserId(uid).size());
        career.put("activeProjects", careerProjectRepository.findByUserId(uid).stream().filter(p -> "IN_PROGRESS".equals(p.getStatus())).count());
        career.put("applications", jobApplicationRepository.findByUserId(uid).size());
        out.put("career", career);

        FinanceSummary finance = financeSummaryService.summary(uid, null);
        out.put("finance", finance);

        out.put("english", englishOverviewController.overview(auth));

        List<Map<String, Object>> goals = goalRepository.findByUserId(uid).stream()
                .filter(g -> "ACTIVE".equals(g.getStatus()))
                .sorted(Comparator.comparing(Goal::getId, Comparator.reverseOrder())).limit(8).map(g -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", g.getId());
                    m.put("title", g.getTitle());
                    m.put("category", g.getCategory());
                    m.put("currentValue", g.getCurrentValue());
                    m.put("targetValue", g.getTargetValue());
                    m.put("unit", g.getUnit());
                    m.put("targetDate", g.getTargetDate());
                    double pct = 0;
                    if (g.getTargetValue() != null && g.getTargetValue().signum() > 0 && g.getCurrentValue() != null) {
                        pct = Math.min(100, g.getCurrentValue().doubleValue() * 100.0 / g.getTargetValue().doubleValue());
                    }
                    m.put("progressPct", Math.round(pct * 10.0) / 10.0);
                    return m;
                }).toList();
        out.put("goals", goals);

        List<Notification> notifications = notificationRepository.findByUserIdOrderByIdDesc(uid);
        out.put("unreadNotifications", notifications.stream().filter(n -> !n.isRead()).count());
        out.put("recentNotifications", notifications.stream().filter(n -> n.getDeliveredAt() != null).limit(5).toList());

        List<UpcomingSocial> social = socialCommitmentController.upcoming(30, auth);
        out.put("upcomingSocial", social.stream().limit(5).toList());

        Map<String, Object> automation = new LinkedHashMap<>();
        automation.put("enabledRules", automationRuleRepository.findByUserId(uid).stream().filter(r -> r.isEnabled()).count());
        automation.put("totalRules", automationRuleRepository.findByUserId(uid).size());
        automation.put("recentExecutions", automationExecutionRepository.findTop100ByUserIdOrderByIdDesc(uid).stream().limit(3).toList());
        out.put("automation", automation);

        FocusSession activeFocus = focusSessionRepository.findByUserIdOrderByIdDesc(uid).stream()
                .filter(s -> "ACTIVE".equals(s.getStatus())).findFirst().orElse(null);
        out.put("activeFocus", activeFocus);

        // Next 7 days: exams and assignments for the "Coming up" strip
        Map<String, Object> coming = new LinkedHashMap<>();
        coming.put("exams", academics.upcomingExams().stream().filter(e -> e.daysLeft() <= 14).limit(4).toList());
        coming.put("assignments", academics.upcomingAssignments().stream().filter(a -> a.daysLeft() != null && a.daysLeft() <= 14).limit(4).toList());
        out.put("comingUp", coming);

        return out;
    }

    @GetMapping("/widgets")
    public List<Map<String, String>> widgets() {
        return List.of(
                widget("schedule", "Today's schedule", "Routine activities for today with live status"),
                widget("tasks", "Tasks", "Due today, overdue and completion summary"),
                widget("habits", "Habits", "Daily check-ins and streaks"),
                widget("health", "Health & fitness", "Workouts, meals, water and sleep"),
                widget("academics", "Academics", "Study time, exams and assignments"),
                widget("career", "Career", "Goals, skills, projects and applications"),
                widget("finance", "Finance", "Monthly income, expense and budgets"),
                widget("english", "English & reading", "Reading and practice momentum"),
                widget("goals", "Goals", "Active goals and progress"),
                widget("reminders", "Notifications", "Latest reminders and alerts"),
                widget("prayer", "Prayer times", "Today's prayer schedule for your city with the next prayer"),
                widget("summary", "Daily summary", "Real metrics and highlights for today"));
    }

    private Map<String, String> widget(String id, String label, String description) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("id", id); m.put("label", label); m.put("description", description);
        return m;
    }

    private boolean open(Task t) {
        String s = t.getStatus() == null ? "TODO" : t.getStatus().toUpperCase(Locale.ROOT);
        return !"DONE".equals(s) && !"CANCELLED".equals(s);
    }
}
