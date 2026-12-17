package com.lifora.api.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifora.api.academic.AcademicExam;
import com.lifora.api.academic.AcademicExamRepository;
import com.lifora.api.academic.AcademicSubject;
import com.lifora.api.academic.AcademicSubjectRepository;
import com.lifora.api.audit.AuditService;
import com.lifora.api.calendar.CalendarEvent;
import com.lifora.api.calendar.CalendarEventRepository;
import com.lifora.api.common.ApiException;
import com.lifora.api.finance.Transaction;
import com.lifora.api.finance.TransactionRepository;
import com.lifora.api.goal.Goal;
import com.lifora.api.goal.GoalRepository;
import com.lifora.api.habit.Habit;
import com.lifora.api.habit.HabitDtos;
import com.lifora.api.habit.HabitLog;
import com.lifora.api.habit.HabitLogRepository;
import com.lifora.api.habit.HabitRepository;
import com.lifora.api.habit.HabitService;
import com.lifora.api.health.SleepRecord;
import com.lifora.api.health.SleepRecordRepository;
import com.lifora.api.health.WaterLog;
import com.lifora.api.health.WaterLogRepository;
import com.lifora.api.personal.JournalEntry;
import com.lifora.api.personal.JournalEntryRepository;
import com.lifora.api.routine.Activity;
import com.lifora.api.routine.ActivityRepository;
import com.lifora.api.routine.Routine;
import com.lifora.api.routine.RoutineDtos;
import com.lifora.api.routine.RoutineRepository;
import com.lifora.api.routine.RoutineService;
import com.lifora.api.task.Task;
import com.lifora.api.task.TaskRepository;
import com.lifora.api.user.PreferenceService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Allowlisted assistant tools. The AI can only reach the operations implemented here; there is no
 * raw SQL, shell or arbitrary HTTP access. Every intent validates its input, operates strictly on
 * records owned by the signed-in user, and writes an audit entry. Deletions and financial changes
 * are staged as pending actions and executed only after the owner confirms them (non-replayable,
 * expiring, owner-bound and re-validated on execution).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiToolService {
    static final int EXPIRY_MINUTES = 15;
    private static final int MAX_LIST = 10;
    private static final Pattern CONFIRM_CANCEL = Pattern.compile("^(confirm|cancel)\\s+(?:action\\s+)?#?(\\d+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern PENDING_LIST = Pattern.compile("^(?:show|list)\\s+(?:my\\s+)?pending\\s+actions?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DELETE = Pattern.compile("^(?:delete|remove)\\s+(task|habit|goal|note|event|exam|activity|transaction)\\s+#?(\\d+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ADD_FINANCE = Pattern.compile("^add\\s+(expense|income)\\s+(?:of\\s+)?(?:৳|bdt|tk|taka)?\\s*(-?\\d+(?:\\.\\d+)?)\\s+(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ADD_ACTIVITY = Pattern.compile("^add\\s+(?:activity|routine\\s+activity)\\s+(.+?)\\s+at\\s+(\\d{1,2}:\\d{2})(?:\\s*(?:-|to)\\s*(\\d{1,2}:\\d{2}))?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ADD_EXAM = Pattern.compile("^add\\s+exam\\s+(.+?)\\s+on\\s+(\\d{4}-\\d{2}-\\d{2})$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ADD_EVENT = Pattern.compile("^add\\s+event\\s+(.+?)\\s+on\\s+(\\d{4}-\\d{2}-\\d{2})(?:\\s+at\\s+(\\d{1,2}:\\d{2}))?$", Pattern.CASE_INSENSITIVE);

    private final TaskRepository taskRepository;
    private final HabitRepository habitRepository;
    private final HabitLogRepository habitLogRepository;
    private final HabitService habitService;
    private final GoalRepository goalRepository;
    private final RoutineRepository routineRepository;
    private final ActivityRepository activityRepository;
    private final RoutineService routineService;
    private final AcademicSubjectRepository subjectRepository;
    private final AcademicExamRepository examRepository;
    private final TransactionRepository transactionRepository;
    private final JournalEntryRepository journalRepository;
    private final CalendarEventRepository eventRepository;
    private final WaterLogRepository waterRepository;
    private final SleepRecordRepository sleepRepository;
    private final PreferenceService preferenceService;
    private final AiPendingActionRepository actionRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public record ToolReply(boolean handled, String message, Long pendingActionId) {
        static ToolReply none() {
            return new ToolReply(false, null, null);
        }
    }

    // ------------------------------------------------------------------ intent routing

    public ToolReply handle(Long userId, String text, String lower) {
        String input = text == null ? "" : text.trim();
        if (input.isEmpty()) return ToolReply.none();
        try {
            Matcher m = CONFIRM_CANCEL.matcher(input);
            if (m.matches()) {
                long id = Long.parseLong(m.group(2));
                if ("confirm".equalsIgnoreCase(m.group(1))) {
                    AiPendingAction action = confirm(userId, id, null);
                    return new ToolReply(true, "Done. " + action.getResultMessage(), null);
                }
                cancel(userId, id);
                return new ToolReply(true, "Cancelled pending action #" + id + ". Nothing was changed.", null);
            }

            if (PENDING_LIST.matcher(input).matches()) {
                return new ToolReply(true, pendingList(userId), null);
            }

            m = DELETE.matcher(input);
            if (m.matches()) {
                return requestDelete(userId, m.group(1).toLowerCase(Locale.ROOT), Long.parseLong(m.group(2)));
            }

            m = ADD_FINANCE.matcher(input);
            if (m.matches()) {
                return requestFinance(userId, m.group(1).toLowerCase(Locale.ROOT), m.group(2), m.group(3));
            }

            m = Pattern.compile("^(?:complete|finish|done)\\s+task\\s+#?(\\d+)$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) {
                long id = Long.parseLong(m.group(1));
                Task task = taskRepository.findByIdAndUserId(id, userId)
                        .orElseThrow(() -> ApiException.notFound("Task #" + id + " not found"));
                task.setStatus("DONE");
                task.setCompletedAt(Instant.now());
                taskRepository.save(task);
                auditService.log(userId, "AI_TASK_COMPLETE", "TASK", String.valueOf(id), "Task completed through the AI assistant");
                return new ToolReply(true, "Task #" + id + " marked as done: **" + task.getTitle() + "**.", null);
            }

            m = Pattern.compile("^(?:complete|check(?:\\s*in)?|done)\\s+habit\\s+#?(\\d+)$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) {
                long id = Long.parseLong(m.group(1));
                Habit habit = habitRepository.findByIdAndUserId(id, userId)
                        .orElseThrow(() -> ApiException.notFound("Habit #" + id + " not found"));
                LocalDate today = today(userId);
                HabitLog existing = habitLogRepository.findByHabitIdAndLogDate(id, today).orElse(null);
                if (existing != null && existing.isCompleted()) {
                    return new ToolReply(true, "Habit #" + id + " (" + habit.getName() + ") is already completed for today.", null);
                }
                HabitDtos.ToggleResult result = habitService.toggle(userId, id, today, "Completed through the AI assistant");
                auditService.log(userId, "AI_HABIT_COMPLETE", "HABIT", String.valueOf(id), "Habit checked in through the AI assistant");
                return new ToolReply(true, "Habit #" + id + " **" + habit.getName() + "** checked in for today. Current streak: " + result.currentStreak() + ".", null);
            }

            m = Pattern.compile("^(?:update|set)\\s+goal\\s+#?(\\d+)\\s+(?:progress|value)\\s+(?:to\\s+)?(-?\\d+(?:\\.\\d{1,2})?)$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) {
                long id = Long.parseLong(m.group(1));
                BigDecimal value = new BigDecimal(m.group(2));
                if (value.signum() < 0 || value.compareTo(new BigDecimal("1000000000")) > 0) {
                    throw ApiException.badRequest("Progress value must be between 0 and 1,000,000,000");
                }
                Goal goal = goalRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Goal #" + id + " not found"));
                goal.setCurrentValue(value);
                boolean reached = goal.getTargetValue() != null && goal.getTargetValue().signum() > 0 && value.compareTo(goal.getTargetValue()) >= 0;
                if (reached) goal.setStatus("COMPLETED");
                else if ("COMPLETED".equals(goal.getStatus())) goal.setStatus("ACTIVE");
                goalRepository.save(goal);
                auditService.log(userId, "AI_GOAL_UPDATE", "GOAL", String.valueOf(id), "Goal progress updated through the AI assistant");
                return new ToolReply(true, "Goal #" + id + " **" + goal.getTitle() + "** progress set to " + value.toPlainString()
                        + " / " + (goal.getTargetValue() == null ? "-" : goal.getTargetValue().toPlainString()) + (reached ? " — marked as completed." : "."), null);
            }

            m = Pattern.compile("^add\\s+habit\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) {
                String name = requireText(m.group(1), 140, "Habit name");
                Habit habit = new Habit();
                habit.setUserId(userId);
                habit.setName(name);
                habit.setCategory("GENERAL");
                habit = habitRepository.save(habit);
                auditService.log(userId, "AI_HABIT_CREATE", "HABIT", String.valueOf(habit.getId()), "Habit created through the AI assistant");
                return new ToolReply(true, "Habit #" + habit.getId() + " created: **" + name + "**.", null);
            }

            m = Pattern.compile("^add\\s+goal\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) {
                String title = requireText(m.group(1), 180, "Goal title");
                LocalDate today = today(userId);
                Goal goal = new Goal();
                goal.setUserId(userId);
                goal.setTitle(title);
                goal.setCategory("PERSONAL");
                goal.setTargetValue(new BigDecimal("100"));
                goal.setCurrentValue(BigDecimal.ZERO);
                goal.setUnit("%");
                goal.setStartDate(today);
                goal.setTargetDate(today.plusDays(90));
                goal.setStatus("ACTIVE");
                goal = goalRepository.save(goal);
                auditService.log(userId, "AI_GOAL_CREATE", "GOAL", String.valueOf(goal.getId()), "Goal created through the AI assistant");
                return new ToolReply(true, "Goal #" + goal.getId() + " created: **" + title + "** (target 100%, due " + goal.getTargetDate() + ").", null);
            }

            m = ADD_ACTIVITY.matcher(input);
            if (m.matches()) {
                String title = requireText(m.group(1), 160, "Activity title");
                LocalTime start = parseTime(m.group(2));
                LocalTime end = m.group(3) != null ? parseTime(m.group(3)) : start.plusMinutes(60);
                if (!end.isAfter(start)) throw ApiException.badRequest("End time must be after the start time");
                Routine routine = routineRepository.findByUserId(userId).stream().findFirst().orElseGet(() -> {
                    Routine r = new Routine();
                    r.setUserId(userId);
                    r.setName("Daily routine");
                    r.setDescription("Created by the AI assistant");
                    return routineRepository.save(r);
                });
                Activity activity = new Activity();
                activity.setUserId(userId);
                activity.setRoutineId(routine.getId());
                activity.setTitle(title);
                activity.setDaysOfWeek("1,2,3,4,5,6,7");
                activity.setStartTime(start);
                activity.setEndTime(end);
                activity.setCategory("GENERAL");
                activity.setActive(true);
                activity.setReminderMinutes(10);
                activity = activityRepository.save(activity);
                auditService.log(userId, "AI_ACTIVITY_CREATE", "ACTIVITY", String.valueOf(activity.getId()), "Routine activity created through the AI assistant");
                return new ToolReply(true, "Activity #" + activity.getId() + " added to your routine: **" + title + "** at " + start + "–" + end + ".", null);
            }

            m = Pattern.compile("^add\\s+subject\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) {
                String name = requireText(m.group(1), 140, "Subject name");
                AcademicSubject subject = new AcademicSubject();
                subject.setUserId(userId);
                subject.setName(name);
                subject.setActive(true);
                subject = subjectRepository.save(subject);
                auditService.log(userId, "AI_SUBJECT_CREATE", "SUBJECT", String.valueOf(subject.getId()), "Subject created through the AI assistant");
                return new ToolReply(true, "Subject #" + subject.getId() + " created: **" + name + "**.", null);
            }

            m = ADD_EXAM.matcher(input);
            if (m.matches()) {
                String title = requireText(m.group(1), 180, "Exam title");
                LocalDate date = parseDate(m.group(2), "Exam date");
                AcademicExam exam = new AcademicExam();
                exam.setUserId(userId);
                exam.setTitle(title);
                exam.setExamDate(date);
                exam.setStatus("UPCOMING");
                exam = examRepository.save(exam);
                auditService.log(userId, "AI_EXAM_CREATE", "EXAM", String.valueOf(exam.getId()), "Exam created through the AI assistant");
                return new ToolReply(true, "Exam #" + exam.getId() + " added: **" + title + "** on " + date + ".", null);
            }

            m = Pattern.compile("^add\\s+(?:note|journal)\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) {
                String content = requireText(m.group(1), 4000, "Note");
                JournalEntry entry = new JournalEntry();
                entry.setUserId(userId);
                entry.setEntryDate(today(userId));
                entry.setTitle(content.length() > 80 ? content.substring(0, 80) : content);
                entry.setContent(content);
                entry.setMood(3);
                entry.setEnergy(3);
                entry = journalRepository.save(entry);
                auditService.log(userId, "AI_NOTE_CREATE", "NOTE", String.valueOf(entry.getId()), "Journal note created through the AI assistant");
                return new ToolReply(true, "Note #" + entry.getId() + " saved.", null);
            }

            m = ADD_EVENT.matcher(input);
            if (m.matches()) {
                String title = requireText(m.group(1), 180, "Event title");
                LocalDate date = parseDate(m.group(2), "Event date");
                ZoneId zone = zone(userId);
                CalendarEvent event = new CalendarEvent();
                event.setUserId(userId);
                event.setTitle(title);
                event.setEventType("EVENT");
                if (m.group(3) != null) {
                    LocalTime time = parseTime(m.group(3));
                    event.setStartAt(date.atTime(time).atZone(zone).toInstant());
                    event.setEndAt(date.atTime(time).plusHours(1).atZone(zone).toInstant());
                    event.setAllDay(false);
                } else {
                    event.setStartAt(date.atStartOfDay(zone).toInstant());
                    event.setEndAt(date.plusDays(1).atStartOfDay(zone).toInstant());
                    event.setAllDay(true);
                }
                event = eventRepository.save(event);
                auditService.log(userId, "AI_EVENT_CREATE", "EVENT", String.valueOf(event.getId()), "Calendar event created through the AI assistant");
                return new ToolReply(true, "Event #" + event.getId() + " added: **" + title + "** on " + date
                        + (m.group(3) != null ? " at " + m.group(3) : " (all day)") + ".", null);
            }

            m = Pattern.compile("^log\\s+water\\s+(\\d{1,5})\\s*(?:ml)?$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) {
                int amount = Integer.parseInt(m.group(1));
                if (amount < 1 || amount > 5000) throw ApiException.badRequest("Water amount must be between 1 and 5000 ml");
                LocalDate today = today(userId);
                WaterLog logEntry = new WaterLog();
                logEntry.setUserId(userId);
                logEntry.setLogDate(today);
                logEntry.setAmountMl(amount);
                logEntry = waterRepository.save(logEntry);
                int total = waterRepository.findByUserIdAndLogDateOrderByIdDesc(userId, today).stream().mapToInt(WaterLog::getAmountMl).sum();
                auditService.log(userId, "AI_WATER_LOG", "WATER", String.valueOf(logEntry.getId()), "Water intake logged through the AI assistant");
                return new ToolReply(true, "Logged " + amount + " ml of water. Today's total: " + total + " ml.", null);
            }

            m = Pattern.compile("^log\\s+sleep\\s+(\\d+(?:\\.\\d{1,2})?)\\s*(?:h|hr|hrs|hours?)?$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) {
                double hours = Double.parseDouble(m.group(1));
                if (hours < 0.5 || hours > 24) throw ApiException.badRequest("Sleep duration must be between 0.5 and 24 hours");
                LocalDate today = today(userId);
                SleepRecord record = new SleepRecord();
                record.setUserId(userId);
                record.setSleepDate(today);
                record.setDurationMinutes((int) Math.round(hours * 60));
                record.setQuality(3);
                record = sleepRepository.save(record);
                auditService.log(userId, "AI_SLEEP_LOG", "SLEEP", String.valueOf(record.getId()), "Sleep logged through the AI assistant");
                return new ToolReply(true, "Logged " + record.getDurationMinutes() + " minutes of sleep for " + today + ".", null);
            }

            m = Pattern.compile("^(?:show|list)\\s+(?:my\\s+)?tasks?$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) return new ToolReply(true, listTasks(userId), null);

            m = Pattern.compile("^(?:show|list)\\s+(?:my\\s+)?habits?$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) return new ToolReply(true, listHabits(userId), null);

            m = Pattern.compile("^(?:show|list)\\s+(?:my\\s+)?goals?$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) return new ToolReply(true, listGoals(userId), null);

            m = Pattern.compile("^(?:show|list)\\s+(?:my\\s+|today'?s?\\s+)?(?:routine|routines|activities|schedule)$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) return new ToolReply(true, listRoutine(userId), null);

            m = Pattern.compile("^(?:show|list)\\s+(?:my\\s+)?subjects?$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) return new ToolReply(true, listSubjects(userId), null);

            m = Pattern.compile("^(?:show|list)\\s+(?:my\\s+)?exams?$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) return new ToolReply(true, listExams(userId), null);

            m = Pattern.compile("^(?:show|list)\\s+(?:my\\s+)?(?:transactions?|expenses?|finances?)$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) return new ToolReply(true, listTransactions(userId), null);

            m = Pattern.compile("^(?:show|list)\\s+(?:my\\s+)?(?:notes?|journal(?:\\s+entries)?)$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) return new ToolReply(true, listNotes(userId), null);

            m = Pattern.compile("^(?:show|list)\\s+(?:my\\s+)?(?:events?|calendar)$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) return new ToolReply(true, listEvents(userId), null);

            m = Pattern.compile("^(?:show|list)\\s+(?:my\\s+)?(?:water|health)(?:\\s+summary)?$", Pattern.CASE_INSENSITIVE).matcher(input);
            if (m.matches()) return new ToolReply(true, healthSummary(userId), null);
        } catch (ApiException e) {
            return new ToolReply(true, "I couldn't do that: " + e.getMessage(), null);
        } catch (Exception e) {
            log.warn("AI tool failed: {}", e.getClass().getSimpleName());
            return new ToolReply(true, "I couldn't do that right now. Please try again.", null);
        }
        return ToolReply.none();
    }

    // ------------------------------------------------------------------ list tools

    private String listTasks(Long userId) {
        List<Task> tasks = taskRepository.findByUserId(userId).stream()
                .filter(t -> t.getStatus() == null || (!"DONE".equalsIgnoreCase(t.getStatus()) && !"CANCELLED".equalsIgnoreCase(t.getStatus())))
                .limit(15).toList();
        if (tasks.isEmpty()) return "You have no open tasks.";
        StringBuilder sb = new StringBuilder("**Your open tasks**\n");
        for (Task task : tasks) {
            sb.append("- #").append(task.getId()).append(" ").append(task.getTitle())
                    .append(task.getDueDate() != null ? " _(" + task.getDueDate() + ")_" : "")
                    .append(" [").append(task.getPriority()).append("]\n");
        }
        sb.append("\nSay `complete task <id>` or `delete task <id>` to act on one.");
        return sb.toString();
    }

    private String listHabits(Long userId) {
        List<Habit> habits = habitRepository.findByUserId(userId).stream().filter(Habit::isActive).limit(MAX_LIST).toList();
        if (habits.isEmpty()) return "You have no active habits yet. Try `add habit Drink water`.";
        StringBuilder sb = new StringBuilder("**Your habits**\n");
        for (Habit h : habits) {
            sb.append("- #").append(h.getId()).append(" ").append(h.getName())
                    .append(" (").append(h.getFrequency()).append(" ×").append(h.getTargetPerPeriod()).append(")\n");
        }
        sb.append("\nSay `complete habit <id>`, `add habit <name>` or `delete habit <id>`.");
        return sb.toString();
    }

    private String listGoals(Long userId) {
        List<Goal> goals = goalRepository.findByUserId(userId).stream().limit(MAX_LIST).toList();
        if (goals.isEmpty()) return "You have no goals yet. Try `add goal Read 12 books`.";
        StringBuilder sb = new StringBuilder("**Your goals**\n");
        for (Goal g : goals) {
            sb.append("- #").append(g.getId()).append(" ").append(g.getTitle())
                    .append(" — ").append(g.getCurrentValue() == null ? "0" : g.getCurrentValue().toPlainString())
                    .append("/").append(g.getTargetValue() == null ? "-" : g.getTargetValue().toPlainString())
                    .append(" ").append(g.getUnit() == null ? "" : g.getUnit())
                    .append(" [").append(g.getStatus()).append("]\n");
        }
        sb.append("\nSay `update goal <id> progress <value>` or `delete goal <id>`.");
        return sb.toString();
    }

    private String listRoutine(Long userId) {
        List<RoutineDtos.TodayItem> items;
        try {
            items = routineService.today(userId, today(userId));
        } catch (Exception e) {
            items = List.of();
        }
        if (items.isEmpty()) {
            List<Activity> activities = activityRepository.findByUserId(userId).stream().limit(MAX_LIST).toList();
            if (activities.isEmpty()) return "Nothing is scheduled in your routine yet. Try `add activity Study at 18:00`.";
            StringBuilder sb = new StringBuilder("**Your routine activities**\n");
            for (Activity a : activities) {
                sb.append("- #").append(a.getId()).append(" ").append(a.getTitle())
                        .append(" ").append(a.getStartTime()).append("–").append(a.getEndTime()).append("\n");
            }
            return sb.toString();
        }
        StringBuilder sb = new StringBuilder("**Today's routine**\n");
        for (RoutineDtos.TodayItem item : items.stream().limit(15).toList()) {
            Activity a = item.activity();
            sb.append("- #").append(a.getId()).append(" ").append(a.getStartTime()).append("–").append(a.getEndTime())
                    .append(" ").append(a.getTitle()).append(" [").append(item.status()).append("]\n");
        }
        sb.append("\nSay `add activity <title> at HH:mm` or `delete activity <id>`.");
        return sb.toString();
    }

    private String listSubjects(Long userId) {
        List<AcademicSubject> subjects = subjectRepository.findByUserId(userId).stream().limit(MAX_LIST).toList();
        if (subjects.isEmpty()) return "You have no subjects yet. Try `add subject Database Management`.";
        StringBuilder sb = new StringBuilder("**Your subjects**\n");
        for (AcademicSubject s : subjects) {
            sb.append("- #").append(s.getId()).append(" ").append(s.getName())
                    .append(s.getCode() != null && !s.getCode().isBlank() ? " (" + s.getCode() + ")" : "").append("\n");
        }
        sb.append("\nSay `add subject <name>` or `delete subject <id>`.");
        return sb.toString();
    }

    private String listExams(Long userId) {
        List<AcademicExam> exams = examRepository.findByUserIdAndExamDateGreaterThanEqualOrderByExamDateAsc(userId, today(userId).minusDays(30))
                .stream().limit(MAX_LIST).toList();
        if (exams.isEmpty()) return "No upcoming exams. Try `add exam Data Structures on 2026-12-30`.";
        StringBuilder sb = new StringBuilder("**Your exams**\n");
        for (AcademicExam e : exams) {
            sb.append("- #").append(e.getId()).append(" ").append(e.getExamDate()).append(" ").append(e.getTitle())
                    .append(" [").append(e.getStatus()).append("]\n");
        }
        sb.append("\nSay `add exam <title> on YYYY-MM-DD` or `delete exam <id>`.");
        return sb.toString();
    }

    private String listTransactions(Long userId) {
        List<Transaction> items = transactionRepository.findByUserId(userId).stream().limit(MAX_LIST).toList();
        if (items.isEmpty()) return "No transactions recorded yet. Try `add expense 250 Lunch` or `add income 5000 Allowance`.";
        StringBuilder sb = new StringBuilder("**Recent transactions**\n");
        for (Transaction t : items) {
            sb.append("- #").append(t.getId()).append(" ").append(t.getTransactionDate()).append(" ").append(t.getType())
                    .append(" ৳").append(t.getAmount() == null ? "0" : t.getAmount().toPlainString())
                    .append(" — ").append(abbreviate(t.getDescription(), 60)).append("\n");
        }
        sb.append("\nSay `add expense <amount> <description>` or `delete transaction <id>` (both need confirmation).");
        return sb.toString();
    }

    private String listNotes(Long userId) {
        List<JournalEntry> entries = journalRepository.findByUserId(userId).stream().limit(MAX_LIST).toList();
        if (entries.isEmpty()) return "You have no journal notes yet. Try `add note Today I studied Java collections`.";
        StringBuilder sb = new StringBuilder("**Your notes**\n");
        for (JournalEntry n : entries) {
            sb.append("- #").append(n.getId()).append(" ").append(n.getEntryDate()).append(" ").append(abbreviate(n.getContent(), 80)).append("\n");
        }
        sb.append("\nSay `add note <text>` or `delete note <id>`.");
        return sb.toString();
    }

    private String listEvents(Long userId) {
        Instant now = Instant.now();
        List<CalendarEvent> events = eventRepository.findByUserId(userId).stream()
                .filter(e -> e.getStartAt() != null && e.getStartAt().isAfter(now.minus(Duration.ofHours(12))))
                .sorted((a, b) -> a.getStartAt().compareTo(b.getStartAt())).limit(MAX_LIST).toList();
        if (events.isEmpty()) return "No upcoming calendar events. Try `add event Dentist on 2026-12-20 at 16:00`.";
        ZoneId zone = zone(userId);
        StringBuilder sb = new StringBuilder("**Upcoming events**\n");
        for (CalendarEvent e : events) {
            String when = e.getStartAt().atZone(zone).toLocalDate() + (e.isAllDay() ? " (all day)" : " " + e.getStartAt().atZone(zone).toLocalTime().withSecond(0).withNano(0));
            sb.append("- #").append(e.getId()).append(" ").append(when).append(" ").append(e.getTitle()).append("\n");
        }
        sb.append("\nSay `add event <title> on YYYY-MM-DD [at HH:mm]` or `delete event <id>`.");
        return sb.toString();
    }

    private String healthSummary(Long userId) {
        LocalDate today = today(userId);
        int water = waterRepository.findByUserIdAndLogDateOrderByIdDesc(userId, today).stream().mapToInt(WaterLog::getAmountMl).sum();
        SleepRecord sleep = sleepRepository.findByUserId(userId).stream()
                .filter(s -> today.equals(s.getSleepDate())).findFirst().orElse(null);
        StringBuilder sb = new StringBuilder("**Health summary for " + today + "**\n");
        sb.append("- Water: ").append(water).append(" / 2000 ml\n");
        if (sleep != null) sb.append("- Sleep: ").append(sleep.getDurationMinutes()).append(" min (quality ").append(sleep.getQuality()).append("/5)\n");
        else sb.append("- Sleep: not logged yet\n");
        sb.append("\nSay `log water <ml>` or `log sleep <hours>`.");
        return sb.toString();
    }

    // ------------------------------------------------------------------ staged actions

    private ToolReply requestDelete(Long userId, String kind, long id) throws Exception {
        String title = switch (kind) {
            case "task" -> taskRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Task #" + id + " not found")).getTitle();
            case "habit" -> habitRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Habit #" + id + " not found")).getName();
            case "goal" -> goalRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Goal #" + id + " not found")).getTitle();
            case "note" -> {
                JournalEntry n = journalRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Note #" + id + " not found"));
                yield abbreviate(n.getTitle() != null && !n.getTitle().isBlank() ? n.getTitle() : n.getContent(), 60);
            }
            case "event" -> eventRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Event #" + id + " not found")).getTitle();
            case "exam" -> examRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Exam #" + id + " not found")).getTitle();
            case "activity" -> activityRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Activity #" + id + " not found")).getTitle();
            case "transaction" -> {
                Transaction t = transactionRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Transaction #" + id + " not found"));
                yield abbreviate(t.getDescription(), 50) + " (৳" + (t.getAmount() == null ? "0" : t.getAmount().toPlainString()) + ")";
            }
            default -> throw ApiException.badRequest("Unsupported record type");
        };
        String summary = "Delete " + kind + " #" + id + " \"" + title + "\"";
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", id);
        payload.put("title", title);
        AiPendingAction action = request(userId, "DELETE_" + kind.toUpperCase(Locale.ROOT), summary, payload);
        return pendingReply(action, summary);
    }

    private ToolReply requestFinance(Long userId, String type, String amountRaw, String descriptionRaw) throws Exception {
        BigDecimal amount;
        try {
            amount = new BigDecimal(amountRaw).setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw ApiException.badRequest("Amount can have at most 2 decimal places");
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("Invalid amount");
        }
        if (amount.compareTo(new BigDecimal("0.01")) < 0 || amount.compareTo(new BigDecimal("1000000")) > 0) {
            throw ApiException.badRequest("Amount must be between 0.01 and 1,000,000");
        }
        String description = requireText(descriptionRaw, 240, "Description");
        String actionType = "expense".equalsIgnoreCase(type) ? "ADD_EXPENSE" : "ADD_INCOME";
        String summary = "Add " + type + " ৳" + amount.toPlainString() + " \"" + description + "\"";
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", type.toUpperCase(Locale.ROOT));
        payload.put("amount", amount.toPlainString());
        payload.put("description", description);
        payload.put("date", today(userId).toString());
        AiPendingAction action = request(userId, actionType, summary, payload);
        return pendingReply(action, summary);
    }

    private ToolReply pendingReply(AiPendingAction action, String summary) {
        return new ToolReply(true, "This action needs your confirmation: **" + summary + "**.\n\nReply `confirm " + action.getId()
                + "` to execute it or `cancel " + action.getId() + "` to discard it. The request expires in " + EXPIRY_MINUTES + " minutes.", action.getId());
    }

    @Transactional
    public AiPendingAction request(Long userId, String actionType, String summary, Map<String, Object> payload) {
        AiPendingAction existing = actionRepository
                .findFirstByUserIdAndActionTypeAndSummaryAndStatus(userId, actionType, summary, "PENDING")
                .orElse(null);
        if (existing != null && existing.getExpiresAt() != null && existing.getExpiresAt().isAfter(Instant.now())) return existing;
        AiPendingAction action = new AiPendingAction();
        action.setUserId(userId);
        action.setActionType(actionType);
        action.setSummary(summary);
        try {
            action.setPayload(objectMapper.writeValueAsString(payload));
        } catch (Exception e) {
            throw ApiException.badRequest("Could not prepare the action");
        }
        action.setStatus("PENDING");
        action.setExpiresAt(Instant.now().plus(EXPIRY_MINUTES, ChronoUnit.MINUTES));
        return actionRepository.save(action);
    }

    public List<AiPendingAction> pending(Long userId) {
        return list(userId, "PENDING");
    }

    public List<AiPendingAction> list(Long userId, String status) {
        return actionRepository.findByUserIdAndStatusOrderByIdDesc(userId, status == null ? "PENDING" : status.toUpperCase(Locale.ROOT));
    }

    private String pendingList(Long userId) {
        List<AiPendingAction> actions = pending(userId);
        if (actions.isEmpty()) return "There are no actions waiting for confirmation.";
        StringBuilder sb = new StringBuilder("**Pending actions**\n");
        actions.forEach(a -> sb.append("- #").append(a.getId()).append(" ").append(a.getSummary())
                .append(" _(").append(a.getActionType()).append(")_\n"));
        sb.append("\nReply `confirm <id>` or `cancel <id>`, or use the buttons in the AI page.");
        return sb.toString();
    }

    @Transactional
    public AiPendingAction confirm(Long userId, Long actionId, HttpServletRequest http) {
        AiPendingAction action = actionRepository.findByIdAndUserId(actionId, userId)
                .orElseThrow(() -> ApiException.notFound("Pending action not found"));
        if (!"PENDING".equals(action.getStatus())) {
            throw ApiException.badRequest("This action is " + action.getStatus().toLowerCase(Locale.ROOT) + " and can no longer be executed");
        }
        if (action.getExpiresAt() != null && action.getExpiresAt().isBefore(Instant.now())) {
            action.setStatus("EXPIRED");
            actionRepository.save(action);
            throw ApiException.badRequest("This confirmation has expired. Ask me again to perform the action");
        }
        String result = execute(userId, action);
        action.setStatus("CONFIRMED");
        action.setExecutedAt(Instant.now());
        action.setResultMessage(result);
        AiPendingAction saved = actionRepository.save(action);
        auditService.log(userId, "AI_ACTION_CONFIRMED", action.getActionType(), String.valueOf(action.getId()), http, action.getSummary());
        return saved;
    }

    @Transactional
    public AiPendingAction cancel(Long userId, Long actionId) {
        AiPendingAction action = actionRepository.findByIdAndUserId(actionId, userId)
                .orElseThrow(() -> ApiException.notFound("Pending action not found"));
        if (!"PENDING".equals(action.getStatus())) {
            throw ApiException.badRequest("This action is already " + action.getStatus().toLowerCase(Locale.ROOT));
        }
        action.setStatus("CANCELLED");
        return actionRepository.save(action);
    }

    /** Re-validates ownership and input, then executes the allowlisted action. */
    private String execute(Long userId, AiPendingAction action) {
        try {
            JsonNode payload = objectMapper.readTree(action.getPayload());
            long id = payload.path("id").asLong();
            switch (action.getActionType()) {
                case "DELETE_TASK" -> {
                    Task task = taskRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Task no longer exists"));
                    taskRepository.delete(task);
                    return "Task \"" + task.getTitle() + "\" deleted.";
                }
                case "DELETE_HABIT" -> {
                    Habit habit = habitRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Habit no longer exists"));
                    habitRepository.delete(habit);
                    return "Habit \"" + habit.getName() + "\" deleted.";
                }
                case "DELETE_GOAL" -> {
                    Goal goal = goalRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Goal no longer exists"));
                    goalRepository.delete(goal);
                    return "Goal \"" + goal.getTitle() + "\" deleted.";
                }
                case "DELETE_NOTE" -> {
                    JournalEntry note = journalRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Note no longer exists"));
                    journalRepository.delete(note);
                    return "Note #" + id + " deleted.";
                }
                case "DELETE_EVENT" -> {
                    CalendarEvent event = eventRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Event no longer exists"));
                    eventRepository.delete(event);
                    return "Event \"" + event.getTitle() + "\" deleted.";
                }
                case "DELETE_EXAM" -> {
                    AcademicExam exam = examRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Exam no longer exists"));
                    examRepository.delete(exam);
                    return "Exam \"" + exam.getTitle() + "\" deleted.";
                }
                case "DELETE_ACTIVITY" -> {
                    Activity activity = activityRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Activity no longer exists"));
                    activityRepository.delete(activity);
                    return "Activity \"" + activity.getTitle() + "\" deleted.";
                }
                case "DELETE_TRANSACTION" -> {
                    Transaction t = transactionRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Transaction no longer exists"));
                    transactionRepository.delete(t);
                    return "Transaction #" + id + " deleted.";
                }
                case "ADD_EXPENSE", "ADD_INCOME" -> {
                    String type = payload.path("type").asText("");
                    if (!"EXPENSE".equals(type) && !"INCOME".equals(type)) throw ApiException.badRequest("Invalid transaction type");
                    BigDecimal amount;
                    try {
                        amount = new BigDecimal(payload.path("amount").asText("0")).setScale(2, RoundingMode.UNNECESSARY);
                    } catch (Exception e) {
                        throw ApiException.badRequest("Invalid amount");
                    }
                    if (amount.compareTo(new BigDecimal("0.01")) < 0 || amount.compareTo(new BigDecimal("1000000")) > 0) {
                        throw ApiException.badRequest("Amount must be between 0.01 and 1,000,000");
                    }
                    String description = requireText(payload.path("description").asText(""), 240, "Description");
                    LocalDate date;
                    try {
                        date = LocalDate.parse(payload.path("date").asText(today(userId).toString()));
                    } catch (DateTimeParseException e) {
                        date = today(userId);
                    }
                    Transaction t = new Transaction();
                    t.setUserId(userId);
                    t.setType(type);
                    t.setAmount(amount);
                    t.setDescription(description);
                    t.setTransactionDate(date);
                    t = transactionRepository.save(t);
                    return (("EXPENSE".equals(type)) ? "Expense" : "Income") + " #" + t.getId() + " of ৳" + amount.toPlainString() + " recorded: \"" + description + "\".";
                }
                default -> throw ApiException.badRequest("Unsupported action type");
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.badRequest("Action failed: " + e.getClass().getSimpleName());
        }
    }

    // ------------------------------------------------------------------ helpers

    private ZoneId zone(Long userId) {
        try {
            return ZoneId.of(preferenceService.getOrCreate(userId).getTimezone());
        } catch (Exception e) {
            return ZoneId.of("Asia/Dhaka");
        }
    }

    private LocalDate today(Long userId) {
        return LocalDate.now(zone(userId));
    }

    private String requireText(String raw, int maxLength, String label) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) throw ApiException.badRequest(label + " is required");
        if (value.length() > maxLength) throw ApiException.badRequest(label + " must be at most " + maxLength + " characters");
        return value;
    }

    private LocalDate parseDate(String raw, String label) {
        LocalDate date;
        try {
            date = LocalDate.parse(raw);
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest(label + " must use YYYY-MM-DD");
        }
        return date;
    }

    private LocalTime parseTime(String raw) {
        String[] parts = raw.split(":");
        int hour = Integer.parseInt(parts[0]);
        int minute = Integer.parseInt(parts[1]);
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) throw ApiException.badRequest("Time must be between 00:00 and 23:59");
        return LocalTime.of(hour, minute);
    }

    private String abbreviate(String value, int max) {
        if (value == null) return "";
        String clean = value.replaceAll("\\s+", " ").trim();
        return clean.length() > max ? clean.substring(0, max - 1) + "…" : clean;
    }
}
