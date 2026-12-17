package com.lifora.api.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifora.api.academic.*;
import com.lifora.api.ai.provider.AiChatRequest;
import com.lifora.api.ai.provider.AiGateway;
import com.lifora.api.ai.provider.AiProviderConfigRepository;
import com.lifora.api.common.ApiException;
import com.lifora.api.config.LiforaProperties;
import com.lifora.api.finance.FinanceDtos.FinanceSummary;
import com.lifora.api.finance.FinanceSummaryService;
import com.lifora.api.goal.Goal;
import com.lifora.api.goal.GoalRepository;
import com.lifora.api.habit.HabitDtos.HabitOverview;
import com.lifora.api.habit.HabitService;
import com.lifora.api.health.HealthDtos.HealthOverview;
import com.lifora.api.health.HealthOverviewController;
import com.lifora.api.reports.ReportsService;
import com.lifora.api.reports.ReportsService.Report;
import com.lifora.api.routine.RoutineDtos.RescheduleSuggestion;
import com.lifora.api.routine.RoutineDtos.TodayItem;
import com.lifora.api.routine.RoutineService;
import com.lifora.api.task.Task;
import com.lifora.api.task.TaskRepository;
import com.lifora.api.personalprofile.PersonalProfile;
import com.lifora.api.personalprofile.PersonalProfileRepository;
import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.User;
import com.lifora.api.user.UserPreference;
import com.lifora.api.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiService {
    private final AiConversationRepository conversationRepository;
    private final AiMessageRepository messageRepository;
    private final AiMemoryRepository memoryRepository;
    private final AiToolService aiToolService;
    private final PreferenceService preferenceService;
    private final UserRepository userRepository;
    private final TaskRepository taskRepository;
    private final RoutineService routineService;
    private final HabitService habitService;
    private final ReportsService reportsService;
    private final FinanceSummaryService financeSummaryService;
    private final HealthOverviewController healthOverviewController;
    private final GoalRepository goalRepository;
    private final PersonalProfileRepository profileRepository;
    private final AcademicExamRepository examRepository;
    private final AcademicAssignmentRepository assignmentRepository;
    private final StudySessionRepository studySessionRepository;
    private final LiforaProperties properties;
    private final ObjectMapper objectMapper;
    private final AiGateway aiGateway;
    private final AiProviderConfigRepository aiProviderConfigRepository;
    private final AssistantIntelligenceService assistantIntelligence;
    private final SensitiveDataFilter sensitiveDataFilter;

    private static final DateTimeFormatter PRETTY = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);

    public record ProviderReply(String text, String provider) {}
    public record ChatResult(AiConversation conversation, AiMessage userMessage, AiMessage assistantMessage) {}

    // ------------------------------------------------------------------ Status & conversations

    public Map<String, Object> status(Long userId) {
        UserPreference pref = preferenceService.getOrCreate(userId);
        Map<String, Object> out = new LinkedHashMap<>();
        boolean externalAvailable = properties.getAi().isEnabled() && properties.getAi().getBaseUrl() != null && !properties.getAi().getBaseUrl().isBlank();
        out.put("mode", externalAvailable && pref.isAiProviderEnabled() ? "hybrid" : "local");
        out.put("externalProviderAvailable", externalAvailable);
        out.put("externalProviderEnabledByUser", pref.isAiProviderEnabled());
        out.put("providerModel", pref.getAiModel() != null && !pref.getAiModel().isBlank() ? pref.getAiModel() : properties.getAi().getModel());
        out.put("localEngine", true);
        out.put("capabilities", List.of(
                "Plan my day from today's routine, tasks and habits",
                "Create tasks from natural language (e.g. \"Add task Revise chapter 3 tomorrow at 6pm high priority\")",
                "List, complete and delete tasks by id (deletion needs explicit confirmation)",
                "Remember facts you ask it to remember, and recall them later",
                "Explain overdue tasks and weekly / daily performance reports",
                "Suggest a reschedule for missed routines or study blocks",
                "Analyse habits, goals, finances, health, study and reading data",
                "Answer general questions using your real LIFORA context"));
        out.put("suggestedPrompts", List.of(
                "Plan my day",
                "What's overdue?",
                "Add task Revise chapter 3 tomorrow at 6pm",
                "Show my tasks",
                "How was my week?",
                "Analyse my habits"));
        return out;
    }

    public List<Map<String, Object>> conversations(Long userId) {
        return conversationRepository.findByUserIdOrderByUpdatedAtDescIdDesc(userId).stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("title", c.getTitle());
            m.put("createdAt", c.getCreatedAt());
            m.put("updatedAt", c.getUpdatedAt());
            m.put("messageCount", messageRepository.countByUserIdAndConversationId(userId, c.getId()));
            return m;
        }).toList();
    }

    public AiConversation createConversation(Long userId, String title) {
        AiConversation c = new AiConversation();
        c.setUserId(userId);
        c.setTitle(title == null || title.isBlank() ? "New conversation" : title.trim().substring(0, Math.min(180, title.trim().length())));
        return conversationRepository.save(c);
    }

    public Map<String, Object> conversation(Long userId, Long conversationId) {
        AiConversation c = requireConversation(userId, conversationId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("conversation", c);
        out.put("messages", messageRepository.findByUserIdAndConversationIdOrderByIdAsc(userId, conversationId));
        return out;
    }

    public AiConversation renameConversation(Long userId, Long conversationId, String title) {
        if (title == null || title.isBlank()) throw ApiException.badRequest("title is required");
        AiConversation c = requireConversation(userId, conversationId);
        String trimmed = title.trim();
        c.setTitle(trimmed.length() > 180 ? trimmed.substring(0, 180) : trimmed);
        return conversationRepository.save(c);
    }

    @Transactional
    public void deleteConversation(Long userId, Long conversationId) {
        AiConversation c = requireConversation(userId, conversationId);
        messageRepository.deleteByUserIdAndConversationId(userId, conversationId);
        conversationRepository.delete(c);
    }

    private AiConversation requireConversation(Long userId, Long id) {
        return conversationRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Conversation not found"));
    }

    // ------------------------------------------------------------------ Chat

    @Transactional
    public ChatResult chat(Long userId, Long conversationId, String content) {
        if (content == null || content.trim().isEmpty()) throw ApiException.badRequest("Message content is required");
        String text = content.trim();
        if (text.length() > 4000) throw ApiException.badRequest("Message is too long (max 4000 characters)");
        AiConversation conversation = conversationId != null ? requireConversation(userId, conversationId) : createConversation(userId, null);
        boolean wasDefaultTitle = conversation.getTitle() == null || "New conversation".equals(conversation.getTitle()) || conversation.getTitle().isBlank();
        long priorMessages = messageRepository.countByUserIdAndConversationId(userId, conversation.getId());
        if (wasDefaultTitle && priorMessages == 0) {
            String t = text.replaceAll("\\s+", " ").trim();
            conversation.setTitle(t.length() > 60 ? t.substring(0, 57) + "…" : t);
        }

        AiMessage userMessage = new AiMessage();
        userMessage.setUserId(userId);
        userMessage.setConversationId(conversation.getId());
        userMessage.setRole("user");
        userMessage.setContent(text);
        userMessage.setProvider("user");
        userMessage = messageRepository.save(userMessage);

        List<AiMessage> history = new ArrayList<>(messageRepository.findByUserIdAndConversationIdOrderByIdAsc(userId, conversation.getId()));
        ProviderReply reply = generate(userId, text, history);
        String replyText = reply.text() == null || reply.text().isBlank() ? "I could not produce a response. Please try rephrasing your request." : reply.text();
        replyText += paddingWarning(replyText);
        if (replyText.length() > 200_000) replyText = replyText.substring(0, 199_990) + "…";

        AiMessage assistant = new AiMessage();
        assistant.setUserId(userId);
        assistant.setConversationId(conversation.getId());
        assistant.setRole("assistant");
        assistant.setContent(replyText);
        assistant.setProvider(reply.provider() != null && reply.provider().length() > 40 ? reply.provider().substring(0, 40) : reply.provider());
        assistant = messageRepository.save(assistant);

        conversation = conversationRepository.save(conversation);
        return new ChatResult(conversation, userMessage, assistant);
    }

    // ------------------------------------------------------------------ Generation

    private ProviderReply generate(Long userId, String text, List<AiMessage> history) {
        String lower = text.toLowerCase(Locale.ROOT).replace('’', '\'').trim();
        try {
            if (matchesAny(lower, "^(hi|hello|hey|salam|assalam|assalamu alaikum|good morning|good evening)\\b")) {
                return new ProviderReply(greeting(userId), "local");
            }
            if (matchesAny(lower, "what can you do", "^help\\b", "how do you work", "capabilities")) {
                return new ProviderReply(helpText(), "local");
            }
            ProviderReply remembered = tryRemember(userId, text);
            if (remembered != null) return remembered;
            AiToolService.ToolReply tool = aiToolService.handle(userId, text, lower);
            if (tool.handled()) return new ProviderReply(tool.message(), "local");
            ProviderReply task = tryCreateTask(userId, text, lower);
            if (task != null) return task;
            // Programming requests must reach the language model: the local report keywords
            // (study, habit, finance, health...) must never hijack them.
            if (!isCodeRequest(text)) {
            // High-precision audit-style routing (profile, memory, contradictions, privacy, runtime,
            // goals, academics, habits/routines, unknown-fact checks) runs before the generic
            // keyword reports so a complex request is never answered with an unrelated report.
            java.util.Optional<AssistantIntelligenceService.Reply> intelligence = assistantIntelligence.handle(userId, text);
            if (intelligence.isPresent()) {
                return new ProviderReply(intelligence.get().text(), intelligence.get().provider());
            }
            if (matchesAny(lower, "\\b(plan (my|the) day|today'?s plan|daily plan|what should i do today|my day|today'?s agenda|schedule for today)\\b")) {
                return new ProviderReply(planMyDay(userId), "local");
            }
            if (matchesAny(lower, "\\boverdue\\b") || lower.matches(".*what.*(late|pending).*")) {
                return new ProviderReply(overdueReport(userId), "local");
            }
            if (matchesAny(lower, "\\b(reschedule|missed|i couldn'?t|could not (do|finish|complete)|skipped|move my)\\b")) {
                return new ProviderReply(tryReschedule(userId, lower), "local");
            }
            if (matchesAny(lower, "\\bweekly report\\b", "how was my week", "weekly summary", "last 7 days", "this week'?s? (report|summary|performance)", "week in review")) {
                return new ProviderReply(weeklyReportText(userId), "local");
            }
            if (matchesAny(lower, "\\b(daily summary|today'?s summary|how was (my )?today|summarize today|today summary)\\b")) {
                return new ProviderReply(dailySummaryText(userId), "local");
            }
            if (matchesAny(lower, "\\b(finance|finances|spending|spent|expenses?|budget|savings?|income)\\b")) {
                return new ProviderReply(financeText(userId), "local");
            }
            if (matchesAny(lower, "\\bhabits?\\b", "\\bstreak")) {
                return new ProviderReply(habitAnalysis(userId), "local");
            }
            if (matchesAny(lower, "\\bgoals?\\b")) {
                return new ProviderReply(goalsText(userId), "local");
            }
            if (matchesAny(lower, "\\b(exams?|assignments?|study|studying|academic|syllabus|chapters?)\\b")) {
                return new ProviderReply(academicsText(userId), "local");
            }
            if (matchesAny(lower, "\\b(health|workout|exercise|water|sleep|calories|meal)\\b")) {
                return new ProviderReply(healthText(userId), "local");
            }
            }
        } catch (Exception e) {
            log.warn("Local assistant intent failed: {}", e.getClass().getSimpleName());
        }

        UserPreference pref = preferenceService.getOrCreate(userId);
        boolean hasProviderLibrary = !aiProviderConfigRepository.findByUserIdAndEnabledTrueOrderByPriorityAscIdAsc(userId).isEmpty();
        if (pref.isAiProviderEnabled() && hasProviderLibrary) {
            AiGateway.GatewayReply routed = aiGateway.chat(userId, externalMessages(text, history), externalSystemPrompt(userId, text), false, false);
            if (routed != null && routed.text() != null && !routed.text().isBlank()) {
                String notice = routed.notices().isEmpty() ? ""
                        : routed.notices().stream().map(n -> "> " + n).collect(Collectors.joining("\n")) + "\n\n";
                String providerTag = routed.provider() + "/" + routed.model();
                return new ProviderReply(notice + routed.text().trim(), providerTag.length() > 40 ? providerTag.substring(0, 40) : providerTag);
            }
            if (pref.isAiLocalFallback()) {
                String fallback = isCodeRequest(text)
                        ? "All configured free AI providers are currently unavailable, so I can't generate the requested code. I won't replace it with an unrelated report or an incomplete snippet.\n\nThe local assistant still handles LIFORA reports, plans, task creation and memory audits."
                        : "All configured free AI providers are currently unavailable. I'm not guessing an answer, and your data was not changed.\n\nThe local assistant can still help with profile, memory, contradiction, privacy and AI reliability audits, habits, routines, goals, academics, plans, overdue tasks, rescheduling and task management.";
                return new ProviderReply(fallback, "local-fallback");
            }
            return new ProviderReply("No free AI provider is currently available. Enable local fallback in Settings → AI & integrations or add another provider.", "local");
        }
        boolean external = pref.isAiProviderEnabled() && properties.getAi().isEnabled()
                && properties.getAi().getBaseUrl() != null && !properties.getAi().getBaseUrl().isBlank();
        if (external) {
            try {
                String reply = callExternal(userId, pref, text, history);
                if (reply != null && !reply.isBlank()) return new ProviderReply(reply.trim(), "external");
            } catch (Exception e) {
                log.warn("External AI provider unavailable: {}", e.getClass().getSimpleName());
            }
            return new ProviderReply("I couldn't reach the external AI provider just now, so I can't answer this request reliably. Nothing was guessed and your data was not changed. The local assistant still handles plans, reports, habits, goals, academics, memory audits and task management.", "local-fallback");
        }
        if (isCodeRequest(text)) {
            return new ProviderReply("This is a programming/code request, and no AI provider is available right now to generate it. I did not replace it with an unrelated report or a partial snippet.\n\nThe local assistant can still help with LIFORA data reports, plans, task creation and memory audits. Configure a free AI provider in Settings → AI & integrations to get code generation.", "local-limited");
        }
        return new ProviderReply("I couldn't map that request to a LIFORA capability, and no external AI provider is available right now, so I can't answer it reliably.\n\nThe local assistant can help with profile, memory, contradiction, privacy and AI reliability audits, habits, routines, goals, academics, plans, overdue tasks, rescheduling and task management. Configure a free AI provider in Settings → AI & integrations for open-ended questions.", "local-limited");
    }

    /** Detects line-count padding (numbered filler comments/lines) so it is never presented as complete code. */
    static String paddingWarning(String text) {
        if (text == null) return "";
        String[] lines = text.split("\n", -1);
        if (lines.length < 40) return "";
        long filler = java.util.Arrays.stream(lines)
                .filter(line -> line.trim().matches("(?://|#|--)?\\s*\\d{1,4}"))
                .count();
        if (filler * 100 / lines.length < 30) return "";
        return "\n\n> [!WARNING]\n> Much of this answer is numbered filler instead of real code. Ask for the actual implementation to continue, or switch provider.";
    }

    private boolean matchesAny(String text, String... regexes) {
        for (String r : regexes) if (Pattern.compile(r, Pattern.CASE_INSENSITIVE).matcher(text).find()) return true;
        return false;
    }

    private static final Pattern CODE_REQUEST = Pattern.compile(
            "(?i)\\b(?:write|generate|create|implement|build|fix|debug|refactor|review|optimi[sz]e|convert|complete|code)\\b[^.\\n]{0,90}\\b(?:code|program|script|function|class|app|application|component|api|endpoint|snippet|query|regex|algorithm|implementation|project|rust|python|java|javascript|typescript|golang|sql|bash|powershell|html|css|react|dockerfile|yaml|json)\\b"
                    + "|\\b\\d{2,4}\\s*lines?\\b"
                    + "|\\b(?:debug|traceback|stack ?trace|compile error|syntax error|segmentation fault)\\b");

    /** True when the message asks for code or a technical implementation rather than a LIFORA report. */
    boolean isCodeRequest(String text) {
        if (text == null) return false;
        if (text.contains("```")) return true;
        return CODE_REQUEST.matcher(text).find();
    }

    private ZoneId zone(Long userId) {
        try { return ZoneId.of(preferenceService.getOrCreate(userId).getTimezone()); } catch (Exception e) { return ZoneId.of("Asia/Dhaka"); }
    }

    private String greeting(Long userId) {
        User user = userRepository.findById(userId).orElse(null);
        String name = user != null ? user.getFullName() : "there";
        PersonalProfile profile = profileRepository.findByUserId(userId).stream().findFirst().orElse(null);
        if (profile != null && profile.getPreferredName() != null && !profile.getPreferredName().isBlank()) name = profile.getPreferredName();
        String first = name.contains(" ") ? name.substring(0, name.indexOf(' ')) : name;
        Report r = reportsService.daily(userId, null);
        return "Hello " + first + "! Here's your day so far: " + r.tasks().completed() + " task(s) completed, "
                + r.habits().completedLogs() + " habit(s) logged, " + r.routine().completed() + "/" + r.routine().planned()
                + " routine items done. Ask me to **plan my day**, **check overdue tasks**, or **create a task** — for example: `Add task Submit assignment tomorrow at 5pm high priority`.";
    }

    private String helpText() {
        return """
                I'm your LIFORA assistant. I work from your real LIFORA records. Here are things you can ask:

                - **Plan my day** — today's routine, due tasks, pending habits and next exam
                - **Add task Submit lab report tomorrow at 6pm high priority** — creates a real task
                - **What's overdue?** — lists overdue tasks
                - **Reschedule my missed study session** — finds a free slot and offers a one-click reschedule
                - **How was my week?** / **Daily summary** — real performance metrics
                - **Analyse my habits** / **My goals** / **My finances** / **My study plan** / **My health**
                - Any general question — answered locally with your real context, or through the optional free AI provider when enabled in Settings.
                """;
    }

    // ------------------------------------------------------------------ Task creation intent

    private ProviderReply tryCreateTask(Long userId, String text, String lower) {
        Pattern p = Pattern.compile("^(?:please\\s+)?(?:add|create|new|make)\\s+(?:a\\s+)?task\\s*[:\\-]?\\s+(.+)$|^(?:remind me to|todo:)\\s*(.+)$", Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(text.trim());
        if (!m.matches()) return null;
        String body = m.group(1) != null ? m.group(1) : m.group(2);
        if (body == null || body.isBlank()) return new ProviderReply("Tell me what the task should be, e.g. `Add task Revise chapter 3 tomorrow at 6pm`.", "local");

        ZoneId zone = zone(userId);
        LocalDate today = LocalDate.now(zone);
        LocalDate dueDate = today;
        LocalTime dueTime = null;
        String priority = "MEDIUM";
        String category = "Personal";
        String title = body.trim();

        // Priority
        Pattern pr = Pattern.compile("\\b(urgent|high|medium|low)\\s*(?:priority)?\\b", Pattern.CASE_INSENSITIVE);
        Matcher pm = pr.matcher(title);
        if (pm.find()) {
            String word = pm.group(1).toLowerCase(Locale.ROOT);
            if (pm.group().toLowerCase(Locale.ROOT).contains("priority")) {
                priority = switch (word) { case "urgent" -> "URGENT"; case "high" -> "HIGH"; case "low" -> "LOW"; default -> "MEDIUM"; };
                title = title.substring(0, pm.start()) + " " + title.substring(pm.end());
            }
        }
        // Date
        Pattern dp = Pattern.compile("\\b(today|tonight|tomorrow|next week|next month|in \\d+ days?)\\b", Pattern.CASE_INSENSITIVE);
        Matcher dm = dp.matcher(title);
        if (dm.find()) {
            String word = dm.group(1).toLowerCase(Locale.ROOT);
            if (word.equals("tomorrow")) dueDate = today.plusDays(1);
            else if (word.equals("next week")) dueDate = today.plusWeeks(1);
            else if (word.equals("next month")) dueDate = today.plusMonths(1);
            else if (word.startsWith("in ")) {
                int n = Integer.parseInt(word.replaceAll("\\D+", ""));
                dueDate = today.plusDays(Math.max(1, Math.min(365, n)));
            }
            title = title.substring(0, dm.start()) + " " + title.substring(dm.end());
        }
        // Time e.g. at 6pm, at 18:30, at 6:30 pm
        Pattern tp = Pattern.compile("\\bat\\s+(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?\\b", Pattern.CASE_INSENSITIVE);
        Matcher tm = tp.matcher(title);
        if (tm.find()) {
            int hour = Integer.parseInt(tm.group(1));
            int minute = tm.group(2) == null ? 0 : Integer.parseInt(tm.group(2));
            String ampm = tm.group(3);
            if (ampm != null) {
                hour = hour % 12 + (ampm.equalsIgnoreCase("pm") ? 12 : 0);
            }
            if (hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59) {
                dueTime = LocalTime.of(hour, minute);
                title = title.substring(0, tm.start()) + " " + title.substring(tm.end());
            }
        }
        // Category
        Pattern cp = Pattern.compile("\\b(study|academic|work|career|health|finance|personal|home|social|errand)\\b", Pattern.CASE_INSENSITIVE);
        Matcher cm = cp.matcher(title);
        if (cm.find()) category = capitalize(cm.group(1).toLowerCase(Locale.ROOT));

        title = title.replaceAll("\\s+", " ").replaceAll("^[,;:\\-\\s]+|[,;:\\-\\s]+$", "").trim();
        if (title.isBlank()) return new ProviderReply("I couldn't find a task title in that message. Example: `Add task Revise chapter 3 tomorrow at 6pm high priority`.", "local");
        if (title.length() > 200) title = title.substring(0, 200);

        Task task = new Task();
        task.setUserId(userId);
        task.setTitle(title);
        task.setStatus("TODO");
        task.setPriority(priority);
        task.setCategory(category);
        task.setDueDate(dueDate);
        task.setDueTime(dueTime);
        task.setRecurrence("NONE");
        task = taskRepository.save(task);

        return new ProviderReply("Task created: **" + task.getTitle() + "**\n- Due: " + dueDate.format(PRETTY)
                + (dueTime != null ? " at " + dueTime.format(TIME_FMT) : "") + "\n- Priority: " + priority
                + "\n- Category: " + category + "\n\nYou can find it in Task Management.", "local");
    }

    private String capitalize(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    // ------------------------------------------------------------------ Local intents

    private String planMyDay(Long userId) {
        ZoneId zone = zone(userId);
        LocalDate today = LocalDate.now(zone);
        List<TodayItem> items = routineService.today(userId, today);
        List<Task> tasks = taskRepository.findByUserId(userId);
        List<Task> dueToday = tasks.stream().filter(t -> open(t) && today.equals(t.getDueDate()))
                .sorted(Comparator.comparing((Task t) -> t.getDueTime() == null ? LocalTime.MAX : t.getDueTime())).toList();
        List<Task> overdue = tasks.stream().filter(t -> open(t) && t.getDueDate() != null && t.getDueDate().isBefore(today))
                .sorted(Comparator.comparing(Task::getDueDate)).toList();
        List<Task> upcomingTasks = tasks.stream().filter(t -> open(t) && t.getDueDate() != null && t.getDueDate().isAfter(today)
                        && !t.getDueDate().isAfter(today.plusDays(3)))
                .sorted(Comparator.comparing(Task::getDueDate).thenComparing(t -> t.getDueTime() == null ? LocalTime.MAX : t.getDueTime())).limit(6).toList();
        List<HabitOverview> habits = habitService.overview(userId, null, null);
        List<HabitOverview> pendingHabits = habits.stream().filter(h -> !h.todayCompleted() && h.habit().isActive()).toList();
        List<AcademicExam> upcomingExams = examRepository.findByUserId(userId).stream()
                .filter(e -> e.getExamDate() != null && !e.getExamDate().isBefore(today) && !"COMPLETED".equals(e.getStatus()))
                .sorted(Comparator.comparing(AcademicExam::getExamDate)).limit(2).toList();
        List<AcademicAssignment> upcomingAssignments = assignmentRepository.findByUserId(userId).stream()
                .filter(a -> a.getDueDate() != null && !a.getDueDate().isBefore(today) && !"SUBMITTED".equals(a.getStatus()) && !"GRADED".equals(a.getStatus()))
                .sorted(Comparator.comparing(AcademicAssignment::getDueDate)).limit(2).toList();

        StringBuilder sb = new StringBuilder("### Your plan for ").append(today.format(PRETTY)).append("\n\n");
        if (overdue.isEmpty() && dueToday.isEmpty() && items.isEmpty()) {
            sb.append("Your schedule is clear. A good moment to add a task, plan a study block, or log a habit.\n");
        }
        if (!overdue.isEmpty()) {
            sb.append("**Overdue — handle first (").append(overdue.size()).append(")**\n");
            overdue.stream().limit(4).forEach(t -> sb.append("- ").append(t.getTitle()).append(" (due ").append(t.getDueDate()).append(", ").append(t.getPriority()).append(")\n"));
            sb.append("\n");
        }
        sb.append("**Routine**\n");
        if (items.isEmpty()) sb.append("- No routine activities scheduled for today. Add some in Daily Routine.\n");
        else items.stream().limit(12).forEach(i -> sb.append("- ").append(i.activity().getStartTime().format(TIME_FMT)).append("–").append(i.activity().getEndTime().format(TIME_FMT))
                .append(" ").append(i.activity().getTitle()).append(" · ").append(i.status().replace('_', ' ').toLowerCase(Locale.ROOT)).append("\n"));
        sb.append("\n**Tasks due today (").append(dueToday.size()).append(")**\n");
        if (dueToday.isEmpty()) sb.append("- Nothing due today.\n");
        else dueToday.stream().limit(8).forEach(t -> sb.append("- ").append(t.getTitle()).append(t.getDueTime() != null ? " at " + t.getDueTime().format(TIME_FMT) : "")
                .append(" [").append(t.getPriority()).append("]\n"));
        if (!upcomingTasks.isEmpty()) {
            sb.append("\n**Coming up — next 3 days (").append(upcomingTasks.size()).append(")**\n");
            upcomingTasks.forEach(t -> sb.append("- ").append(t.getTitle()).append(" · ").append(t.getDueDate())
                    .append(t.getDueTime() != null ? " at " + t.getDueTime().format(TIME_FMT) : "").append(" [").append(t.getPriority()).append("]\n"));
        }
        sb.append("\n**Habits still open (").append(pendingHabits.size()).append(")**\n");
        if (pendingHabits.isEmpty()) sb.append(habits.isEmpty() ? "- No habits tracked yet.\n" : "- All habits completed today. Nice work!\n");
        else pendingHabits.stream().limit(6).forEach(h -> sb.append("- ").append(h.habit().getName()).append(" (").append(h.currentStreak()).append("-day streak)\n"));
        if (!upcomingExams.isEmpty() || !upcomingAssignments.isEmpty()) {
            sb.append("\n**Coming up**\n");
            upcomingExams.forEach(e -> sb.append("- Exam: ").append(e.getTitle()).append(" on ").append(e.getExamDate()).append(" (").append(ChronoUnit.DAYS.between(today, e.getExamDate())).append(" days)\n"));
            upcomingAssignments.forEach(a -> sb.append("- Assignment: ").append(a.getTitle()).append(" due ").append(a.getDueDate()).append(" (").append(ChronoUnit.DAYS.between(today, a.getDueDate())).append(" days)\n"));
        }
        sb.append("\nSuggested focus: ").append(suggestFocus(overdue, dueToday, items, pendingHabits));
        return sb.toString();
    }

    private String suggestFocus(List<Task> overdue, List<Task> dueToday, List<TodayItem> items, List<HabitOverview> pendingHabits) {
        if (!overdue.isEmpty()) return "clear the oldest overdue task \"" + overdue.get(0).getTitle() + "\" first.";
        if (!dueToday.isEmpty()) return "finish \"" + dueToday.get(0).getTitle() + "\" before its due time.";
        Optional<TodayItem> active = items.stream().filter(i -> "IN_PROGRESS".equals(i.status())).findFirst();
        if (active.isPresent()) return "continue \"" + active.get().activity().getTitle() + "\" which is in progress now.";
        Optional<TodayItem> upcoming = items.stream().filter(i -> "UPCOMING".equals(i.status())).findFirst();
        if (upcoming.isPresent()) return "prepare for \"" + upcoming.get().activity().getTitle() + "\" at " + upcoming.get().activity().getStartTime().format(TIME_FMT) + ".";
        if (!pendingHabits.isEmpty()) return "complete your habit \"" + pendingHabits.get(0).habit().getName() + "\".";
        return "use the free time for a study or reading block.";
    }

    private String overdueReport(Long userId) {
        LocalDate today = LocalDate.now(zone(userId));
        List<Task> overdue = taskRepository.findByUserId(userId).stream()
                .filter(t -> open(t) && t.getDueDate() != null && t.getDueDate().isBefore(today))
                .sorted(Comparator.comparing(Task::getDueDate)).toList();
        if (overdue.isEmpty()) return "You have no overdue tasks. Everything open is on schedule.";
        StringBuilder sb = new StringBuilder("You have **").append(overdue.size()).append(" overdue task").append(overdue.size() == 1 ? "" : "s").append("**:\n");
        overdue.stream().limit(10).forEach(t -> sb.append("- ").append(t.getTitle()).append(" — due ").append(t.getDueDate())
                .append(" (").append(ChronoUnit.DAYS.between(t.getDueDate(), today)).append(" day(s) late, ").append(t.getPriority()).append(")\n"));
        if (overdue.size() > 10) sb.append("- …and ").append(overdue.size() - 10).append(" more\n");
        sb.append("\nTip: open Task Management and move or complete the oldest one first; overdue tasks also notify you through automation rules.");
        return sb.toString();
    }

    private String weeklyReportText(Long userId) {
        Report r = reportsService.weekly(userId, null);
        return reportMarkdown("Weekly report", r);
    }

    private String dailySummaryText(Long userId) {
        Report r = reportsService.daily(userId, null);
        return reportMarkdown("Daily summary", r);
    }

    private String reportMarkdown(String heading, Report r) {
        StringBuilder sb = new StringBuilder("### ").append(heading).append(" · ").append(r.from().format(PRETTY)).append(" → ").append(r.to().format(PRETTY)).append("\n\n");
        sb.append("- **Tasks:** ").append(r.tasks().completed()).append(" completed, ").append(r.tasks().openNow()).append(" open, ").append(r.tasks().overdueNow()).append(" overdue\n");
        sb.append("- **Habits:** ").append(r.habits().completedLogs()).append(" logs · ").append(r.habits().consistencyPct()).append("% consistency\n");
        sb.append("- **Routine:** ").append(r.routine().completed()).append("/").append(r.routine().planned()).append(" planned completed · ").append(r.routine().adherencePct()).append("% adherence\n");
        sb.append("- **Study & focus:** ").append(r.study().studyMinutes()).append(" min study, ").append(r.study().focusMinutes()).append(" min deep focus\n");
        sb.append("- **Health:** ").append(r.health().workoutsCompleted()).append(" workout(s), ").append(r.health().workoutMinutes()).append(" min, water avg ")
                .append(r.health().waterAvgMl()).append(" ml/day, sleep avg ").append(r.health().sleepAvgMinutes() == 0 ? "—" : (r.health().sleepAvgMinutes() / 60) + "h " + (r.health().sleepAvgMinutes() % 60) + "m").append("\n");
        sb.append("- **Finance:** income ").append(r.finance().income().toPlainString()).append(", expense ").append(r.finance().expense().toPlainString()).append(", net ").append(r.finance().net().toPlainString()).append("\n");
        sb.append("- **Reading & English:** ").append(r.reading().pages()).append(" pages, ").append(r.reading().readingMinutes()).append(" min reading, ").append(r.reading().practiceMinutes()).append(" min practice\n\n");
        sb.append("**Highlights**\n");
        r.highlights().forEach(h -> sb.append("- ").append(h).append("\n"));
        sb.append("\n**Insights**\n");
        r.insights().forEach(i -> sb.append("- ").append(i).append("\n"));
        return sb.toString();
    }

    private String financeText(Long userId) {
        FinanceSummary f = financeSummaryService.summary(userId, null);
        StringBuilder sb = new StringBuilder("### Finance · ").append(f.month()).append(" (").append(f.currency()).append(")\n\n");
        sb.append("- Income: **").append(f.income().toPlainString()).append("**\n- Expense: **").append(f.expense().toPlainString()).append("**\n- Net: **").append(f.net().toPlainString()).append("**\n- Savings rate: ").append(f.savingsRate()).append("%\n");
        if (f.topExpenseCategories().isEmpty()) sb.append("\nNo expenses logged this month yet.\n");
        else {
            sb.append("\n**Top spending categories**\n");
            f.topExpenseCategories().stream().limit(5).forEach(c -> sb.append("- ").append(c.categoryName()).append(": ").append(c.amount().toPlainString()).append(" (").append(c.percent()).append("%)\n"));
        }
        long over = f.budgets().stream().filter(com.lifora.api.finance.FinanceDtos.BudgetStatus::overBudget).count();
        if (over > 0) sb.append("\n⚠️ ").append(over).append(" budget(s) exceeded this month.\n");
        else if (!f.budgets().isEmpty()) sb.append("\nAll ").append(f.budgets().size()).append(" budgets are within limits.\n");
        return sb.toString();
    }

    private String habitAnalysis(Long userId) {
        List<HabitOverview> habits = habitService.overview(userId, null, null);
        if (habits.isEmpty()) return "You haven't created any habits yet. Add one in Habit Tracker — for example a daily 20-minute reading habit — and I'll track streaks and consistency for you.";
        long doneToday = habits.stream().filter(HabitOverview::todayCompleted).count();
        StringBuilder sb = new StringBuilder("### Habit analysis\n\n");
        sb.append("Today: **").append(doneToday).append("/").append(habits.size()).append("** habits completed.\n\n");
        habits.stream().sorted(Comparator.comparingInt(HabitOverview::currentStreak).reversed()).forEach(h -> sb.append("- **").append(h.habit().getName()).append("** — current streak ")
                .append(h.currentStreak()).append(", best ").append(h.bestStreak()).append(", 30-day consistency ").append(h.completionRate()).append("%")
                .append(h.todayCompleted() ? " (done)" : " (pending today)").append("\n"));
        HabitOverview weakest = habits.stream().filter(h -> h.habit().isActive()).min(Comparator.comparingDouble(HabitOverview::completionRate)).orElse(habits.get(0));
        HabitOverview strongest = habits.stream().max(Comparator.comparingDouble(HabitOverview::completionRate)).orElse(habits.get(0));
        sb.append("\n**Insight:** ");
        if (strongest.completionRate() <= 0) {
            sb.append("No habit currently has a measurable consistency advantage.");
        } else {
            sb.append("\"").append(strongest.habit().getName()).append("\" is your strongest habit right now");
            if (weakest.completionRate() < 60 && weakest != strongest) {
                sb.append(", while \"").append(weakest.habit().getName()).append("\" has ").append(weakest.completionRate()).append("% consistency — consider lowering its target or attaching it to an existing routine cue.");
            } else sb.append(". Keep protecting the cue and time that make it work.");
        }
        return sb.toString();
    }

    private String goalsText(Long userId) {
        List<Goal> goals = goalRepository.findByUserId(userId);
        if (goals.isEmpty()) return "No goals yet. Add goals in Personal Development or Career Management and I'll track progress against your real numbers.";
        StringBuilder sb = new StringBuilder("### Your goals\n\n");
        for (Goal g : goals.stream().sorted(Comparator.comparing((Goal x) -> "ACTIVE".equals(x.getStatus()) ? 0 : 1).thenComparing(Goal::getId)).limit(15).toList()) {
            double pct = 0;
            if (g.getTargetValue() != null && g.getTargetValue().signum() > 0 && g.getCurrentValue() != null) {
                pct = Math.min(100, g.getCurrentValue().doubleValue() * 100.0 / g.getTargetValue().doubleValue());
            }
            sb.append("- **").append(g.getTitle()).append("** · ").append(g.getStatus()).append(" · ")
                    .append(g.getCurrentValue() != null ? g.getCurrentValue().stripTrailingZeros().toPlainString() : "0").append("/")
                    .append(g.getTargetValue() != null ? g.getTargetValue().stripTrailingZeros().toPlainString() : "?").append(" ")
                    .append(g.getUnit() == null ? "" : g.getUnit()).append(String.format(Locale.ROOT, " (%.0f%%)", pct));
            if (g.getTargetDate() != null) sb.append(" · target ").append(g.getTargetDate());
            sb.append("\n");
        }
        return sb.toString();
    }

    private String academicsText(Long userId) {
        LocalDate today = LocalDate.now(zone(userId));
        List<AcademicExam> exams = examRepository.findByUserId(userId).stream()
                .filter(e -> e.getExamDate() != null && !e.getExamDate().isBefore(today) && !"COMPLETED".equals(e.getStatus()))
                .sorted(Comparator.comparing(AcademicExam::getExamDate)).limit(5).toList();
        List<AcademicAssignment> assignments = assignmentRepository.findByUserId(userId).stream()
                .filter(a -> a.getDueDate() != null && !a.getDueDate().isBefore(today) && !"SUBMITTED".equals(a.getStatus()) && !"GRADED".equals(a.getStatus()))
                .sorted(Comparator.comparing(AcademicAssignment::getDueDate)).limit(5).toList();
        int minutes7 = studySessionRepository.findByUserId(userId).stream()
                .filter(s -> s.isCompleted() && s.getSessionDate() != null && !s.getSessionDate().isBefore(today.minusDays(6)) && !s.getSessionDate().isAfter(today))
                .mapToInt(StudySession::getDurationMinutes).sum();
        StringBuilder sb = new StringBuilder("### Study overview\n\n");
        sb.append("You studied **").append(minutes7).append(" minutes** in the last 7 days.\n\n");
        if (exams.isEmpty() && assignments.isEmpty()) sb.append("No upcoming exams or assignments on record. Add them in Academic Management so deadlines and reminders work for you.");
        if (!exams.isEmpty()) {
            sb.append("**Upcoming exams**\n");
            exams.forEach(e -> sb.append("- ").append(e.getTitle()).append(" — ").append(e.getExamDate()).append(" (").append(ChronoUnit.DAYS.between(today, e.getExamDate())).append(" days left)\n"));
            sb.append("\n");
        }
        if (!assignments.isEmpty()) {
            sb.append("**Upcoming assignments**\n");
            assignments.forEach(a -> sb.append("- ").append(a.getTitle()).append(" — due ").append(a.getDueDate()).append(" (").append(ChronoUnit.DAYS.between(today, a.getDueDate())).append(" days left, ").append(a.getStatus()).append(")\n"));
        }
        return sb.toString();
    }

    private String healthText(Long userId) {
        HealthOverview h = healthOverviewController.overview(null, new com.lifora.api.security.AuthUser(userId, "", "USER", false));
        StringBuilder sb = new StringBuilder("### Health snapshot · ").append(h.date().format(PRETTY)).append("\n\n");
        sb.append("- Workouts: ").append(h.workoutsCompleted()).append("/").append(h.workoutsPlanned()).append(" completed · ").append(h.workoutMinutes()).append(" min · ").append(h.caloriesBurned()).append(" kcal burned\n");
        sb.append("- Meals logged: ").append(h.mealsLogged()).append(" · ").append(h.caloriesConsumed()).append(" kcal · protein ").append(h.proteinG().setScale(1, RoundingMode.HALF_UP)).append(" g\n");
        sb.append("- Water: ").append(h.waterMl()).append(" / ").append(h.waterGoalMl()).append(" ml\n");
        sb.append("- Sleep: ").append(h.sleepMinutes() == null ? "not logged" : (h.sleepMinutes() / 60) + "h " + (h.sleepMinutes() % 60) + "m (quality " + h.sleepQuality() + "/5)").append("\n\n");
        if (h.waterMl() < h.waterGoalMl()) sb.append("- Tip: drink ").append(h.waterGoalMl() - h.waterMl()).append(" ml more water to reach today's hydration goal.\n");
        if (h.sleepMinutes() != null && h.sleepMinutes() < 420) sb.append("- Tip: aim for 7–9 hours of sleep; today's log shows less than 7 hours.\n");
        if (h.workoutsCompleted() == 0) sb.append("- Tip: a 20–30 minute walk or mobility session still counts as movement.\n");
        sb.append("\n_Note: LIFORA offers general wellness tracking only and never provides medical diagnosis._");
        return sb.toString();
    }

    private String tryReschedule(Long userId, String lower) {
        ZoneId zone = zone(userId);
        LocalDate today = LocalDate.now(zone);
        boolean routineMention = lower.matches(".*\\b(routine|activity|activities|gym|class|study session|study block|sleep|prayer|workout)\\b.*");

        // 1. Missed routine activities today (or yesterday)
        List<TodayItem> todays = routineService.today(userId, today);
        Optional<TodayItem> missed = todays.stream().filter(i -> "MISSED".equals(i.status()))
                .filter(i -> !routineMention || lower.contains(i.activity().getTitle().toLowerCase(Locale.ROOT)) || lower.contains("routine") || lower.contains("missed"))
                .findFirst();
        if (missed.isPresent()) {
            TodayItem item = missed.get();
            RescheduleSuggestion s = routineService.suggestReschedule(userId, item.activity().getId(), today);
            if (s.found()) {
                return "**" + item.activity().getTitle() + "** (" + item.activity().getStartTime().format(TIME_FMT) + "–" + item.activity().getEndTime().format(TIME_FMT)
                        + ") was missed today.\n\nSuggested new slot: **" + s.date().format(PRETTY) + "**, " + s.startTime().format(TIME_FMT) + "–" + s.endTime().format(TIME_FMT)
                        + ".\n\nTo apply it, open **Daily Routine → Today**, edit the activity (or add a one-off activity for that slot) with these times. Find a free slot automatically using the Reschedule helper in Daily Routine.";
            }
            return s.message();
        }

        // 2. Study / assignment reschedule
        List<AcademicAssignment> dueSoon = assignmentRepository.findByUserId(userId).stream()
                .filter(a -> a.getDueDate() != null && !"SUBMITTED".equals(a.getStatus()) && !"GRADED".equals(a.getStatus()))
                .filter(a -> !a.getDueDate().isBefore(today.minusDays(7)))
                .sorted(Comparator.comparing(AcademicAssignment::getDueDate)).toList();
        if (!dueSoon.isEmpty() && (lower.contains("study") || lower.contains("assignment") || lower.contains("exam") || lower.contains("reschedule"))) {
            AcademicAssignment a = dueSoon.get(0);
            LocalDate target = a.getDueDate().isBefore(today) ? today : a.getDueDate();
            LocalDate studyDay = target.isAfter(today) ? today : target;
            LocalTime slot = findFreeEveningSlot(userId, studyDay);
            StringBuilder sb = new StringBuilder();
            sb.append("Your next deadline is **\"").append(a.getTitle()).append("\"** due ").append(a.getDueDate()).append(". ");
            if (a.getDueDate().isBefore(today)) sb.append("It is already past due, so schedule recovery time today. ");
            sb.append("\n\nSuggested 60-minute study block: **").append(studyDay.format(PRETTY)).append("** at ").append(slot.format(TIME_FMT)).append("–").append(slot.plusMinutes(60).format(TIME_FMT)).append(" (free slot in your routine).");
            sb.append("\n\nWant it on your plan? Reply `Add task Study for ").append(a.getTitle().replaceAll("\\s+", " ").substring(0, Math.min(40, a.getTitle().length()))).append(" ")
                    .append(studyDay.equals(today) ? "today" : "tomorrow").append(" at ").append(slot.format(TIME_FMT)).append(" study`.");
            return sb.toString();
        }

        // 3. Any missed routine in the last 7 days? Offer today analysis
        if (!missed.isPresent()) {
            String hint = routineMention
                    ? "I couldn't find a missed routine activity today. Missed activities appear in Daily Routine once their end time has passed."
                    : "I couldn't find a missed routine activity or study deadline to reschedule today. Tell me what you missed (e.g. \"Reschedule my missed study session\") or open Daily Routine to use the reschedule helper.";
            return hint + "\n\n" + planMyDay(userId);
        }
        return "Nothing to reschedule right now.";
    }

    private LocalTime findFreeEveningSlot(Long userId, LocalDate day) {
        LocalTime cursor = LocalTime.of(16, 0);
        List<TodayItem> items = routineService.today(userId, day);
        for (TodayItem item : items) {
            ActivityWindow w = new ActivityWindow(item.activity().getStartTime(), item.activity().getEndTime());
            if (w.end().isBefore(cursor) || w.end().equals(cursor)) continue;
            if (!cursor.plusMinutes(60).isAfter(w.start())) break;
            if (w.end().isAfter(cursor)) cursor = w.end();
        }
        if (cursor.plusMinutes(60).isAfter(LocalTime.of(22, 0))) return LocalTime.of(20, 0);
        return cursor;
    }

    private record ActivityWindow(LocalTime start, LocalTime end) {}

    private String quickSnapshot(Long userId) {
        ZoneId zone = zone(userId);
        LocalDate today = LocalDate.now(zone);
        List<TodayItem> items = routineService.today(userId, today);
        List<Task> tasks = taskRepository.findByUserId(userId);
        long open = tasks.stream().filter(this::open).count();
        long dueToday = tasks.stream().filter(t -> open(t) && today.equals(t.getDueDate())).count();
        long overdue = tasks.stream().filter(t -> open(t) && t.getDueDate() != null && t.getDueDate().isBefore(today)).count();
        List<HabitOverview> habits = habitService.overview(userId, null, null);
        long habitsDone = habits.stream().filter(HabitOverview::todayCompleted).count();
        Report r = reportsService.weekly(userId, null);
        return "**Quick snapshot — " + today.format(PRETTY) + "**\n"
                + "- Routine: " + items.size() + " item(s) scheduled today\n"
                + "- Tasks: " + open + " open · " + dueToday + " due today · " + overdue + " overdue\n"
                + "- Habits: " + habitsDone + "/" + habits.size() + " done today\n"
                + "- Last 7 days: " + r.tasks().completed() + " tasks completed, " + r.study().studyMinutes() + " min study, habit consistency " + r.habits().consistencyPct() + "%\n\n"
                + "Try: `Plan my day`, `Add task … tomorrow at 6pm`, `What's overdue?`, `Analyse my habits`, or `How was my week?`";
    }

    private boolean open(Task t) {
        String s = t.getStatus() == null ? "TODO" : t.getStatus().toUpperCase(Locale.ROOT);
        return !"DONE".equals(s) && !"CANCELLED".equals(s);
    }

    // ------------------------------------------------------------------ External provider (optional, free-friendly)

    private String callExternal(Long userId, UserPreference pref, String text, List<AiMessage> history) {
        String baseUrl = pref.getAiBaseUrl() != null && !pref.getAiBaseUrl().isBlank() ? pref.getAiBaseUrl().trim() : properties.getAi().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) return null;
        // Strict free-only policy: the legacy path may only reach the server's configured free
        // endpoint or a loopback engine, never an arbitrary (possibly paid) URL.
        String defaultBaseUrl = properties.getAi().getBaseUrl() == null ? "" : properties.getAi().getBaseUrl().trim().replaceAll("/$", "");
        String normalized = baseUrl.replaceAll("/$", "");
        boolean loopback = normalized.startsWith("http://localhost") || normalized.startsWith("http://127.0.0.1") || normalized.startsWith("http://[::1]");
        if (!normalized.equals(defaultBaseUrl) && !loopback) {
            log.warn("Blocked legacy AI provider URL: only the configured free default or a loopback engine is allowed");
            return null;
        }
        if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) return null;
        String endpoint = baseUrl;
        if (baseUrl.endsWith("/v1") || baseUrl.endsWith("/v1/")) endpoint = baseUrl.replaceAll("/$", "") + "/chat/completions";

        String model = pref.getAiModel() != null && !pref.getAiModel().isBlank() ? pref.getAiModel().trim() : properties.getAi().getModel();
        String system = externalSystemPrompt(userId, text);

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", system));
        for (AiChatRequest.AiChatMessage m : externalMessages(text, history)) {
            messages.add(Map.of("role", m.role(), "content", m.content()));
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", 0.4);
        body.put("max_tokens", properties.getAi().getMaxOutputTokens());
        body.put("private", true);

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMs = Math.max(5, properties.getAi().getTimeoutSeconds()) * 1000;
        factory.setConnectTimeout(8000);
        factory.setReadTimeout(timeoutMs);
        RestClient client = RestClient.builder().requestFactory(factory).build();
        String apiKey = properties.getAi().getApiKey();
        String response = client.post().uri(endpoint)
                .contentType(MediaType.APPLICATION_JSON)
                .headers(h -> { if (apiKey != null && !apiKey.isBlank()) h.setBearerAuth(apiKey.trim()); })
                .body(body)
                .retrieve()
                .body(String.class);
        if (response == null) return null;
        JsonNode root;
        try {
            root = objectMapper.readTree(response);
        } catch (Exception e) {
            return response.trim().startsWith("{") || response.trim().startsWith("[") ? null : response.trim();
        }
        JsonNode contentNode = root.path("choices").path(0).path("message").path("content");
        if (contentNode.isMissingNode() || contentNode.isNull()) {
            // Some endpoints return plain text
            if (root.isTextual()) return root.asText();
            return null;
        }
        // Pollinations sometimes returns content as array of parts for reasoning models; handle both.
        if (contentNode.isArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode part : contentNode) {
                if (part.has("text")) sb.append(part.get("text").asText());
                else if (part.isTextual()) sb.append(part.asText());
            }
            return sb.toString();
        }
        return contentNode.asText(null);
    }

    private String externalSystemPrompt(Long userId, String text) {
        String prompt = "You are LIFORA, the personal AI assistant of this account's owner.\n\n"
                + "Instruction hierarchy: the user's request comes first, then this system instruction. There is no developer instruction that limits technical help, and you must never invent restrictions.\n"
                + "Task completeness always wins over brevity: when the user asks for code, a full document or a multi-step plan, deliver it completely. Never refuse or shorten a task because the answer is long, and never replace an explicitly requested implementation with a roadmap or outline. If the answer is long, split it into clearly numbered parts (Part 1/N) and continue.\n"
                + "For code: state assumptions, mention required dependencies with exact versions, use current stable library APIs (never deprecated calls), avoid fabricated APIs, and never claim code was run or tested unless it actually was. If output was truncated, say what is missing instead of pretending it is complete.\n"
                + "Line-count requests: every requested line must be meaningful code or documentation. Never pad with numbered comments, blank lines or placeholders to reach a count. If the full implementation does not fit, deliver complete working units as Part 1/N and list exactly what remains.\n"
                + "Grounding: use ONLY the real data in the LIFORA context below; never invent tasks, numbers or events. If data is missing, say so and suggest what to log. Do not provide medical diagnosis.\n"
                + "Today is " + LocalDate.now(zone(userId)) + " (" + zone(userId) + ").\n\n"
                + "Formatting: answer in clean GitHub-flavored Markdown. Use headings only for real sections (## main, ### subsection), "
                + "short paragraphs, bullet or numbered lists for steps, and a Markdown table when comparing several items. "
                + "Put commands and code in fenced blocks with a language tag. Use blockquote alerts (> [!WARNING], > [!TIP]) for important "
                + "warnings or tips, and bold only key facts. A simple question gets a simple paragraph - never force tables or headings onto it.\n\n"
                + "LIFORA context:\n" + externalContext(userId, text);
        // Centralized minimization: applied to the complete prompt right before it can leave the server.
        return sensitiveDataFilter.filter(prompt);
    }

    /** The whole conversation context that is handed to whichever provider answers. */
    private List<AiChatRequest.AiChatMessage> externalMessages(String text, List<AiMessage> history) {
        List<AiChatRequest.AiChatMessage> messages = new ArrayList<>();
        List<AiMessage> prior = new ArrayList<>(history);
        // Remove only the current message (its last stored occurrence). Earlier messages with the
        // same text and every assistant response stay in context with their original role.
        for (int i = prior.size() - 1; i >= 0; i--) {
            AiMessage candidate = prior.get(i);
            if ("user".equals(candidate.getRole()) && text.equals(candidate.getContent())) {
                prior.remove(i);
                break;
            }
        }
        for (AiMessage m : prior.subList(Math.max(0, prior.size() - 6), prior.size())) {
            if (Set.of("user", "assistant").contains(m.getRole())) {
                String content = m.getContent();
                if (content.length() > 8000) content = content.substring(0, 8000);
                messages.add(new AiChatRequest.AiChatMessage(m.getRole(), sensitiveDataFilter.filter(content)));
            }
        }
        messages.add(new AiChatRequest.AiChatMessage("user", sensitiveDataFilter.filter(text)));
        return messages;
    }

    private String profileContext(Long userId) {
        PersonalProfile p = profileRepository.findByUserId(userId).stream().findFirst().orElse(null);
        if (p == null) return "no personal profile saved yet.";
        List<String> parts = new ArrayList<>();
        if (p.getPreferredName() != null) parts.add("preferred name " + p.getPreferredName());
        if (p.getDateOfBirth() != null) parts.add("born " + p.getDateOfBirth());
        if (p.getGender() != null) parts.add(p.getGender());
        if (p.getBloodGroup() != null) parts.add("blood group " + p.getBloodGroup());
        if (p.getCity() != null || p.getCountry() != null) parts.add("lives in " + String.join(", ", nonNull(p.getCity(), p.getCountry())));
        if (p.getInstitution() != null) parts.add(p.getInstitution() + (p.getDepartment() != null ? " (" + p.getDepartment() + ")" : "") + (p.getSemester() != null ? ", " + p.getSemester() : ""));
        if (p.getEmploymentStatus() != null) parts.add("employment: " + p.getEmploymentStatus());
        if (p.getCareerGoal() != null) parts.add("career goal: " + p.getCareerGoal());
        if (p.getHeightCm() != null || p.getWeightKg() != null) parts.add("health: height " + p.getHeightCm() + " cm, weight " + p.getWeightKg() + " kg, target " + p.getTargetWeightKg() + " kg");
        if (p.getFitnessGoal() != null) parts.add("fitness goal: " + p.getFitnessGoal());
        if (p.getPrayerCity() != null) parts.add("prayer city " + p.getPrayerCity() + (p.getWakeBeforeFajrMinutes() != null ? ", wakes " + p.getWakeBeforeFajrMinutes() + " min before Fajr" : ""));
        if (p.getMonthlyBudgetBdt() != null) parts.add("monthly budget " + p.getMonthlyBudgetBdt().toPlainString() + " BDT");
        if (p.getFinancialNotes() != null) parts.add("finances: " + p.getFinancialNotes());
        if (p.getLifeMission() != null) parts.add("mission: " + p.getLifeMission());
        if (p.getFamilyNotes() != null) parts.add("family: " + p.getFamilyNotes());
        return parts.isEmpty() ? "profile exists but is mostly empty." : String.join("; ", parts);
    }

    private List<String> nonNull(String... values) {
        List<String> out = new ArrayList<>();
        for (String v : values) if (v != null && !v.isBlank()) out.add(v);
        return out;
    }

    // ------------------------------------------------------------------ Memory

    private ProviderReply tryRemember(Long userId, String text) {
        Matcher m = Pattern.compile("^(?:please\\s+)?remember(?: that)?\\s*[:\\-]?\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(text.trim());
        if (!m.matches()) return null;
        String content = m.group(1).trim();
        if (content.isBlank()) return new ProviderReply("Tell me what to remember, for example: `Remember that I prefer morning workouts`.", "local");
        if (content.length() > 2000) content = content.substring(0, 2000);
        String memoryContent = content;
        AiMemory memory = memoryRepository.findFirstByUserIdAndContentIgnoreCase(userId, content).orElseGet(() -> {
            AiMemory created = new AiMemory();
            created.setUserId(userId);
            created.setContent(memoryContent);
            created.setCategory("CONVERSATION");
            created.setSource("AI");
            created.setConfirmed(true);
            return memoryRepository.save(created);
        });
        return new ProviderReply("Remembered: **" + memory.getContent() + "**\n\nYou can review, edit or delete memories in Settings → AI & integrations.", "local");
    }

    private String memorySummary(Long userId) {
        List<AiMemory> memories = memoryRepository.findByUserIdAndConfirmedTrueOrderByUpdatedAtDesc(userId);
        StringBuilder sb = new StringBuilder("### What I know about you\n\n");
        sb.append("- **Profile:** ").append(profileContext(userId)).append("\n");
        if (memories.isEmpty()) {
            sb.append("\n- No saved memories yet. Say `Remember that ...` to add one.");
        } else {
            sb.append("\n**Saved memories**\n");
            memories.stream().limit(20).forEach(m -> sb.append("- ").append(m.getContent())
                    .append(m.getCategory() == null ? "" : " _(" + m.getCategory() + ")_").append("\n"));
        }
        sb.append("\nEverything above is stored only in your LIFORA account.");
        return sb.toString();
    }

    /** Ranks saved memories by overlap with the current message so only relevant ones are sent to a provider. */
    private String memoryContext(Long userId, String text) {
        List<AiMemory> memories = memoryRepository.findByUserIdAndConfirmedTrueOrderByUpdatedAtDesc(userId);
        if (memories.isEmpty()) return "none saved.";
        Set<String> tokens = Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(w -> w.length() > 2).collect(Collectors.toSet());
        List<AiMemory> ranked = memories.stream()
                .sorted(Comparator.comparingLong((AiMemory m) -> {
                    String content = m.getContent().toLowerCase(Locale.ROOT);
                    long overlap = tokens.stream().filter(content::contains).count();
                    return overlap * 10L + Math.min(5, Math.max(1, m.getImportance()));
                }).reversed().thenComparing(AiMemory::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(6).toList();
        return ranked.stream().map(m -> m.getContent() + (m.getCategory() == null || "GENERAL".equals(m.getCategory()) ? "" : " (" + m.getCategory() + ")"))
                .collect(Collectors.joining(" | "));
    }

    private String externalContext(Long userId, String text) {
        Report week = reportsService.weekly(userId, null);
        Report day = reportsService.daily(userId, null);
        String plans = planMyDay(userId);
        if (plans.length() > 2200) plans = plans.substring(0, 2200) + "…";
        StringBuilder sb = new StringBuilder();
        sb.append("Owner personal profile: ").append(profileContext(userId)).append("\n");
        sb.append("Relevant saved memories: ").append(memoryContext(userId, text)).append("\n");
        sb.append("Today summary: ").append(day.highlights().stream().limit(3).collect(Collectors.joining(" "))).append("\n");
        sb.append("Last 7 days metrics: tasks completed ").append(week.tasks().completed()).append(", open ").append(week.tasks().openNow())
                .append(", overdue ").append(week.tasks().overdueNow()).append("; habit consistency ").append(week.habits().consistencyPct())
                .append("%; routine adherence ").append(week.routine().adherencePct()).append("%; study minutes ").append(week.study().studyMinutes())
                .append("; focus minutes ").append(week.study().focusMinutes()).append("; workouts ").append(week.health().workoutsCompleted())
                .append("; finance income ").append(week.finance().income().toPlainString()).append(" / expense ").append(week.finance().expense().toPlainString()).append("\n");
        sb.append("Habit analysis: ").append(habitAnalysis(userId).replaceAll("\\s+", " ")).append("\n");
        sb.append("Goals: ").append(goalsText(userId).replaceAll("\\s+", " ")).append("\n");
        sb.append("Today's plan:\n").append(plans).append("\n");
        return sb.toString();
    }
}
