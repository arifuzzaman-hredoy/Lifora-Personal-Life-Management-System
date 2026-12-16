package com.lifora.api.reports;

import com.lifora.api.academic.StudySession;
import com.lifora.api.academic.StudySessionRepository;
import com.lifora.api.common.ApiException;
import com.lifora.api.english.PracticeSession;
import com.lifora.api.english.PracticeSessionRepository;
import com.lifora.api.english.ReadingLog;
import com.lifora.api.english.ReadingLogRepository;
import com.lifora.api.finance.Transaction;
import com.lifora.api.finance.TransactionRepository;
import com.lifora.api.habit.HabitLog;
import com.lifora.api.habit.HabitLogRepository;
import com.lifora.api.habit.HabitRepository;
import com.lifora.api.health.*;
import com.lifora.api.routine.Activity;
import com.lifora.api.routine.ActivityLog;
import com.lifora.api.routine.ActivityLogRepository;
import com.lifora.api.routine.ActivityRepository;
import com.lifora.api.routine.RoutineService;
import com.lifora.api.task.Task;
import com.lifora.api.task.TaskRepository;
import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.UserPreference;
import com.lifora.api.wellness.FocusSession;
import com.lifora.api.wellness.FocusSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class ReportsService {
    private final TaskRepository taskRepository;
    private final HabitRepository habitRepository;
    private final HabitLogRepository habitLogRepository;
    private final ActivityRepository activityRepository;
    private final ActivityLogRepository activityLogRepository;
    private final StudySessionRepository studySessionRepository;
    private final WorkoutRepository workoutRepository;
    private final WaterLogRepository waterLogRepository;
    private final SleepRecordRepository sleepRepository;
    private final MealRepository mealRepository;
    private final TransactionRepository transactionRepository;
    private final ReadingLogRepository readingLogRepository;
    private final PracticeSessionRepository practiceSessionRepository;
    private final FocusSessionRepository focusSessionRepository;
    private final PreferenceService preferenceService;

    public record TaskMetrics(int created, int completed, int openNow, int overdueNow, double completionRate) {}
    public record HabitMetrics(int activeHabits, int completedLogs, double consistencyPct) {}
    public record RoutineMetrics(int planned, int completed, int skipped, double adherencePct) {}
    public record StudyMetrics(int studyMinutes, int studySessions, int focusMinutes, int focusSessions, double avgDistractionsPerFocus) {}
    public record HealthMetrics(int workoutsCompleted, int workoutMinutes, int waterAvgMl, int sleepAvgMinutes, int caloriesAvg) {}
    public record FinanceMetrics(BigDecimal income, BigDecimal expense, BigDecimal net) {}
    public record ReadingMetrics(int pages, int readingMinutes, int practiceMinutes) {}
    public record Report(LocalDate from, LocalDate to, int days, String period,
                         TaskMetrics tasks, HabitMetrics habits, RoutineMetrics routine, StudyMetrics study,
                         HealthMetrics health, FinanceMetrics finance, ReadingMetrics reading,
                         List<String> highlights, List<String> insights) {}

    private ZoneId zone(Long userId) {
        try {
            UserPreference pref = preferenceService.getOrCreate(userId);
            return ZoneId.of(pref.getTimezone());
        } catch (Exception e) {
            return ZoneId.of("Asia/Dhaka");
        }
    }

    public LocalDate today(Long userId) {
        return LocalDate.now(zone(userId));
    }

    public Report daily(Long userId, LocalDate date) {
        LocalDate day = date != null ? date : today(userId);
        return build(userId, day, day, "daily");
    }

    public Report weekly(Long userId, LocalDate endDate) {
        LocalDate end = endDate != null ? endDate : today(userId);
        return build(userId, end.minusDays(6), end, "weekly");
    }

    public Report lastSevenDays(Long userId) {
        LocalDate end = today(userId);
        return build(userId, end.minusDays(6), end, "weekly");
    }

    public Report monthly(Long userId, String month) {
        YearMonth ym;
        try {
            ym = month != null && !month.isBlank() ? YearMonth.parse(month) : YearMonth.from(today(userId));
        } catch (Exception e) {
            throw ApiException.badRequest("month must be in YYYY-MM format");
        }
        return build(userId, ym.atDay(1), ym.atEndOfMonth(), "monthly");
    }

    public Report range(Long userId, LocalDate from, LocalDate to) {
        if (from == null || to == null) throw ApiException.badRequest("from and to are required");
        if (to.isBefore(from)) throw ApiException.badRequest("'to' must be on or after 'from'");
        if (ChronoUnit.DAYS.between(from, to) > 366) throw ApiException.badRequest("Range is limited to 366 days");
        return build(userId, from, to, "custom");
    }

    private Report build(Long userId, LocalDate from, LocalDate to, String period) {
        ZoneId zone = zone(userId);
        LocalDate today = LocalDate.now(zone);
        int days = (int) ChronoUnit.DAYS.between(from, to) + 1;
        LocalDate effectiveEnd = to.isAfter(today) ? today : to;
        int elapsedDays = effectiveEnd.isBefore(from) ? 0 : (int) ChronoUnit.DAYS.between(from, effectiveEnd) + 1;
        int divisor = Math.max(1, elapsedDays);

        // ---- Tasks ----
        List<Task> tasks = taskRepository.findByUserId(userId);
        int created = (int) tasks.stream().filter(t -> t.getCreatedAt() != null
                && inRange(t.getCreatedAt().atZone(zone).toLocalDate(), from, to)).count();
        List<Task> completedTasks = tasks.stream().filter(t -> "DONE".equals(t.getStatus()) && t.getCompletedAt() != null
                && inRange(t.getCompletedAt().atZone(zone).toLocalDate(), from, to)).toList();
        int openNow = (int) tasks.stream().filter(t -> isOpen(t)).count();
        int overdueNow = (int) tasks.stream().filter(t -> isOpen(t) && t.getDueDate() != null && t.getDueDate().isBefore(today)).count();
        int openAtEnd = 0;
        for (Task t : tasks) {
            boolean createdByEnd = t.getCreatedAt() == null || !t.getCreatedAt().atZone(zone).toLocalDate().isAfter(to);
            boolean doneByEnd = "DONE".equals(t.getStatus()) && t.getCompletedAt() != null
                    && !t.getCompletedAt().atZone(zone).toLocalDate().isAfter(to);
            boolean cancelled = "CANCELLED".equals(t.getStatus());
            if (createdByEnd && !doneByEnd && !cancelled) openAtEnd++;
        }
        double taskRate = (completedTasks.size() + openAtEnd) == 0 ? 0
                : round1(completedTasks.size() * 100.0 / (completedTasks.size() + openAtEnd));

        // ---- Habits ----
        int activeHabits = (int) habitRepository.findByUserId(userId).stream().filter(h -> h.isActive()).count();
        List<HabitLog> habitLogs = habitLogRepository.findByUserIdAndLogDateBetween(userId, from, to).stream()
                .filter(HabitLog::isCompleted).toList();
        double habitConsistency = activeHabits == 0 || elapsedDays == 0 ? 0
                : Math.min(100.0, round1(habitLogs.size() * 100.0 / (activeHabits * elapsedDays)));

        // ---- Routine ----
        int planned = 0;
        List<Activity> activities = activityRepository.findByUserId(userId).stream().filter(a -> Boolean.TRUE.equals(a.isActive())).toList();
        if (!activities.isEmpty() && days <= 366) {
            for (LocalDate d = from; !d.isAfter(effectiveEnd); d = d.plusDays(1)) {
                final int dow = d.getDayOfWeek().getValue();
                for (Activity a : activities) {
                    if (RoutineService.hasDay(a.getDaysOfWeek(), dow) && a.getStartTime() != null && a.getEndTime() != null) planned++;
                }
            }
        }
        List<ActivityLog> routineLogs = activityLogRepository.findByUserIdAndLogDateBetweenOrderByLogDateDesc(userId, from, to);
        int routineCompleted = (int) routineLogs.stream().filter(l -> "COMPLETED".equals(l.getStatus())).count();
        int routineSkipped = (int) routineLogs.stream().filter(l -> "SKIPPED".equals(l.getStatus())).count();
        double adherence = planned == 0 ? 0 : Math.min(100.0, round1(routineCompleted * 100.0 / planned));

        // ---- Study / Focus ----
        List<StudySession> study = studySessionRepository.findByUserId(userId).stream()
                .filter(s -> s.isCompleted() && s.getSessionDate() != null && inRange(s.getSessionDate(), from, to)).toList();
        int studyMinutes = study.stream().mapToInt(StudySession::getDurationMinutes).sum();
        List<FocusSession> focus = focusSessionRepository.findByUserId(userId).stream()
                .filter(s -> "COMPLETED".equals(s.getStatus()) && s.getStartAt() != null
                        && inRange(s.getStartAt().atZone(zone).toLocalDate(), from, to)).toList();
        int focusMinutes = focus.stream().mapToInt(s -> s.getActualMinutes() == null ? 0 : s.getActualMinutes()).sum();
        double avgDistractions = focus.isEmpty() ? 0 : round1(focus.stream().mapToInt(FocusSession::getDistractionCount).average().orElse(0));

        // ---- Health ----
        List<Workout> workouts = workoutRepository.findByUserId(userId).stream()
                .filter(w -> "COMPLETED".equals(w.getStatus()) && w.getWorkoutDate() != null && inRange(w.getWorkoutDate(), from, to)).toList();
        int workoutMinutes = workouts.stream().mapToInt(Workout::getDurationMinutes).sum();
        int waterTotal = waterLogRepository.findByUserId(userId).stream()
                .filter(w -> w.getLogDate() != null && inRange(w.getLogDate(), from, to)).mapToInt(WaterLog::getAmountMl).sum();
        List<SleepRecord> sleeps = sleepRepository.findByUserId(userId).stream()
                .filter(s -> s.getSleepDate() != null && inRange(s.getSleepDate(), from, to)).toList();
        int sleepAvg = sleeps.isEmpty() ? 0 : (int) Math.round(sleeps.stream().mapToInt(SleepRecord::getDurationMinutes).average().orElse(0));
        List<Meal> meals = mealRepository.findByUserId(userId).stream()
                .filter(m -> m.getMealDate() != null && inRange(m.getMealDate(), from, to)).toList();
        int caloriesTotal = meals.stream().mapToInt(m -> m.getCalories() == null ? 0 : m.getCalories()).sum();

        // ---- Finance ----
        List<Transaction> txs = transactionRepository.findByUserId(userId).stream()
                .filter(t -> t.getTransactionDate() != null && inRange(t.getTransactionDate(), from, to)).toList();
        BigDecimal income = txs.stream().filter(t -> "INCOME".equals(t.getType())).map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expense = txs.stream().filter(t -> "EXPENSE".equals(t.getType())).map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        // ---- Reading / English practice ----
        List<ReadingLog> readingLogs = readingLogRepository.findByUserId(userId).stream()
                .filter(l -> l.getLogDate() != null && inRange(l.getLogDate(), from, to)).toList();
        int pages = readingLogs.stream().mapToInt(ReadingLog::getPagesRead).sum();
        int readingMinutes = readingLogs.stream().mapToInt(ReadingLog::getMinutes).sum();
        int practiceMinutes = practiceSessionRepository.findByUserId(userId).stream()
                .filter(p -> p.isCompleted() && p.getSessionDate() != null && inRange(p.getSessionDate(), from, to))
                .mapToInt(PracticeSession::getDurationMinutes).sum();

        List<String> highlights = new ArrayList<>();
        List<String> insights = new ArrayList<>();
        if (completedTasks.size() > 0) highlights.add("Completed " + completedTasks.size() + " task" + (completedTasks.size() == 1 ? "" : "s") + " in this period.");
        if (overdueNow > 0) insights.add(overdueNow + " task" + (overdueNow == 1 ? " is" : "s are") + " currently overdue. Consider rescheduling or breaking them into smaller steps.");
        if (activeHabits > 0) insights.add("Habit consistency is " + habitConsistency + "% across " + activeHabits + " active habit" + (activeHabits == 1 ? "" : "s") + ".");
        if (planned > 0) insights.add("Routine adherence is " + adherence + "% (" + routineCompleted + " of " + planned + " planned activities completed).");
        if (studyMinutes > 0) highlights.add("Logged " + studyMinutes + " minutes of focused study across " + study.size() + " session" + (study.size() == 1 ? "" : "s") + ".");
        if (focusMinutes > 0) highlights.add("Completed " + focus.size() + " deep-focus session" + (focus.size() == 1 ? "" : "s") + " (" + focusMinutes + " minutes).");
        if (!workouts.isEmpty()) highlights.add(completedMetric("Completed " + workouts.size() + " workout", "s", " totaling " + workoutMinutes + " minutes."));
        if (sleepAvg > 0) insights.add("Average sleep was " + (sleepAvg / 60) + "h " + (sleepAvg % 60) + "m per logged night.");
        if (!txs.isEmpty()) insights.add(income.signum() > 0 ? "Savings rate this period: " + round1(income.subtract(expense).doubleValue() * 100.0 / income.doubleValue()) + "%." : "Expenses this period: " + expense.toPlainString() + ".");
        if (readingMinutes > 0 || pages > 0) highlights.add("Read " + pages + " pages in " + readingMinutes + " minutes.");
        if (highlights.isEmpty()) highlights.add("No recorded activity yet for this period. Start by logging a task, habit, or study session.");
        if (insights.isEmpty()) insights.add("Keep logging daily — insights become more useful as your real data grows.");

        return new Report(from, to, days, period,
                new TaskMetrics(created, completedTasks.size(), openNow, overdueNow, taskRate),
                new HabitMetrics(activeHabits, habitLogs.size(), habitConsistency),
                new RoutineMetrics(planned, routineCompleted, routineSkipped, adherence),
                new StudyMetrics(studyMinutes, study.size(), focusMinutes, focus.size(), avgDistractions),
                new HealthMetrics(workouts.size(), workoutMinutes, waterTotal / divisor, sleepAvg, caloriesTotal / divisor),
                new FinanceMetrics(income.setScale(2, RoundingMode.HALF_UP), expense.setScale(2, RoundingMode.HALF_UP), income.subtract(expense).setScale(2, RoundingMode.HALF_UP)),
                new ReadingMetrics(pages, readingMinutes, practiceMinutes),
                highlights, insights);
    }

    private String completedMetric(String a, String b, String c) { return a + b + c; }

    private boolean isOpen(Task t) {
        String s = t.getStatus() == null ? "TODO" : t.getStatus().toUpperCase(Locale.ROOT);
        return !"DONE".equals(s) && !"CANCELLED".equals(s);
    }

    private boolean inRange(LocalDate d, LocalDate from, LocalDate to) {
        return !d.isBefore(from) && !d.isAfter(to);
    }

    private double round1(double v) { return Math.round(v * 10.0) / 10.0; }
}
