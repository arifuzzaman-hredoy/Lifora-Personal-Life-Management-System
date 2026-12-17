package com.lifora.api.ai;

import com.lifora.api.academic.*;
import com.lifora.api.ai.provider.AiDiagnosticsService;
import com.lifora.api.career.CareerGoalRepository;
import com.lifora.api.career.CareerProjectRepository;
import com.lifora.api.career.CareerSkillRepository;
import com.lifora.api.career.JobApplicationRepository;
import com.lifora.api.finance.Budget;
import com.lifora.api.finance.BudgetRepository;
import com.lifora.api.finance.SavingsGoal;
import com.lifora.api.finance.SavingsGoalRepository;
import com.lifora.api.finance.Transaction;
import com.lifora.api.finance.TransactionRepository;
import com.lifora.api.goal.Goal;
import com.lifora.api.goal.GoalRepository;
import com.lifora.api.habit.HabitDtos.HabitOverview;
import com.lifora.api.habit.HabitService;
import com.lifora.api.health.HealthDtos.HealthOverview;
import com.lifora.api.health.HealthOverviewController;
import com.lifora.api.personalprofile.PersonalProfile;
import com.lifora.api.personalprofile.PersonalProfileRepository;
import com.lifora.api.routine.RoutineDtos.TodayItem;
import com.lifora.api.routine.RoutineService;
import com.lifora.api.task.Task;
import com.lifora.api.task.TaskRepository;
import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.UserPreference;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * High-precision natural-language router for LIFORA's audit-style questions.
 *
 * The previous assistant matched any keyword anywhere in a message, so a request that merely
 * mentioned finance answered with the finance report. This router runs before the generic report
 * keywords, recognises whole-intent families (profile, memory, contradictions, privacy, runtime,
 * habits/routines, goals, academics, unknown-fact checks) in English and Bangla, and always
 * answers the actual question from real data - or says honestly what is not available.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AssistantIntelligenceService {
    public record Reply(String text, String provider) {}
    public record MemoryConflict(AiMemory a, AiMemory b, String field, String valueA, String valueB, boolean canBothBeTrue) {}

    private final AiMemoryRepository memoryRepository;
    private final GoalRepository goalRepository;
    private final AcademicSubjectRepository subjectRepository;
    private final AcademicExamRepository examRepository;
    private final AcademicAssignmentRepository assignmentRepository;
    private final StudySessionRepository studySessionRepository;
    private final HabitService habitService;
    private final RoutineService routineService;
    private final AiDiagnosticsService diagnosticsService;
    private final PreferenceService preferenceService;
    private final PersonalProfileRepository profileRepository;
    private final SavingsGoalRepository savingsRepository;
    private final BudgetRepository budgetRepository;
    private final TransactionRepository transactionRepository;
    private final TaskRepository taskRepository;
    private final HealthOverviewController healthOverviewController;
    private final CareerGoalRepository careerGoalRepository;
    private final CareerSkillRepository careerSkillRepository;
    private final CareerProjectRepository careerProjectRepository;
    private final JobApplicationRepository jobApplicationRepository;

    private static final Pattern PROFILE = Pattern.compile("\\b(personal profile|profile audit|my profile|about me|who am i|complete profile|what do you know about me)\\b|(আমার প্রোফাইল|আমার সম্পর্কে|ব্যক্তিগত প্রোফাইল|আমি কে)", Pattern.CASE_INSENSITIVE);
    private static final Pattern MEMORY = Pattern.compile("\\b(memory|memory accuracy|memories|memory audit|what do you remember|list (my )?memor|\\d+ memor|memory from|show memor)\\b|(স্মৃতি|মেমোরি|মনে আছে)", Pattern.CASE_INSENSITIVE);
    private static final Pattern CONTRADICTION = Pattern.compile("\\b(contradiction|conflicts?|conflicting|inconsisten|contradictory)\\b|(দ্বন্দ্ব|অসঙ্গতি|পরস্পরবিরোধী)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRIVACY = Pattern.compile("\\b(privacy|sensitive data|data protection|personal data stored|data audit)\\b|(গোপনীয়তা|সংবেদনশীল তথ্য|ব্যক্তিগত তথ্য)", Pattern.CASE_INSENSITIVE);
    private static final Pattern RELIABILITY = Pattern.compile("\\b(ai reliability|provider reliability|ai diagnostics|runtime diagnostics|failover|provider status|ai runtime|reliability report)\\b|(নির্ভরযোগ্যতা|প্রোভাইডার|ফেইলওভার|এআই রানটাইম)", Pattern.CASE_INSENSITIVE);
    private static final Pattern LANGUAGE = Pattern.compile("\\b(language consistency|bilingual|bangla and english|english and bangla)\\b|(ভাষা|বাংলা.{0,20}ইংরেজি|ইংরেজি.{0,20}বাংলা)", Pattern.CASE_INSENSITIVE);
    private static final Pattern HALLUCINATION = Pattern.compile("\\b(hallucination|hallucinate|fabricat|made up|reliable answer|answer check)\\b|(ভুল তথ্য|মনগড়া|নির্ভরযোগ্য উত্তর)", Pattern.CASE_INSENSITIVE);
    private static final Pattern UNKNOWN_FACT = Pattern.compile("\\b(what('s| is) my (current )?(income|bank balance|cgpa|gpa|weight|emergency fund|daily study hours|study hours|latest exam result|latest commit|github commit)|how much (do i earn|is in my bank)|my current (income|cgpa|balance))\\b|(আমার (আয়|ব্যাংক ব্যালেন্স|সিজিপিএ|জিপিএ|ওজন|ইমার্জেন্সি ফান্ড|স্টাডি আওয়ার))", Pattern.CASE_INSENSITIVE);
    private static final Pattern HABIT_ROUTINE = Pattern.compile("\\b(habits?|routines?)\\b.*\\b(report|analysis|status|overview|summary|intelligence|tracking|check-?in)\\b|\\b(habits?)\\b.*\\b(routines?)\\b|\\b(routines?)\\b.*\\b(habits?)\\b|(অভ্যাস|রুটিন).*(রিপোর্ট|বিশ্লেষণ|অবস্থা)", Pattern.CASE_INSENSITIVE);
    private static final Pattern GOAL = Pattern.compile("\\b(goal intelligence|goal report|goal status|goals? overview|all (my )?goals|my goals|list (my )?goals|goal progress)\\b|(লক্ষ্যের (রিপোর্ট|তালিকা|অবস্থা)|আমার লক্ষ্য)", Pattern.CASE_INSENSITIVE);
    private static final Pattern ACADEMIC = Pattern.compile("\\b(academic (history|intelligence|status|report)|exam history|exam status|semester history|class schedule|results? and gpa|academic overview|study overview|upcoming exams?)\\b|(একাডেমিক|পরীক্ষার (ইতিহাস|অবস্থা)|সেমিস্টার|ফলাফল ও জিপিএ)", Pattern.CASE_INSENSITIVE);

    /** Returns a reply when the message is an audit-style request this service understands. */
    public Optional<Reply> handle(Long userId, String text) {
        if (text == null || text.isBlank()) return Optional.empty();
        if (PROFILE.matcher(text).find()) return Optional.of(new Reply(personalProfile(userId), "local-profile"));
        // Conflict, privacy, runtime and verification wording outranks a plain "memory" mention, so
        // "identify conflicting memories" asks for a contradiction audit, not a memory listing.
        if (CONTRADICTION.matcher(text).find()) return Optional.of(new Reply(contradictionAudit(userId), "local-conflicts"));
        if (PRIVACY.matcher(text).find()) return Optional.of(new Reply(privacyAudit(userId), "local-privacy"));
        if (RELIABILITY.matcher(text).find()) return Optional.of(new Reply(aiReliability(userId), "local-ai-runtime"));
        if (LANGUAGE.matcher(text).find()) return Optional.of(new Reply(languageConsistency(userId), "local-language"));
        if (HALLUCINATION.matcher(text).find() || UNKNOWN_FACT.matcher(text).find()) return Optional.of(new Reply(unknownInformation(userId), "local-verification"));
        if (MEMORY.matcher(text).find()) return Optional.of(new Reply(memoryAudit(userId, requestedCount(text)), "local-memory"));
        List<String> domains = detectDomains(text);
        if (domains.size() >= 2) return Optional.of(new Reply(multiDomainReport(userId, domains, text), "local-multi"));
        if (HABIT_ROUTINE.matcher(text).find()) return Optional.of(new Reply(habitRoutineReport(userId), "local-habit-routine"));
        if (GOAL.matcher(text).find()) return Optional.of(new Reply(goalIntelligence(userId), "local-goals"));
        if (ACADEMIC.matcher(text).find()) return Optional.of(new Reply(academicIntelligence(userId), "local-academics"));
        return Optional.empty();
    }

    private int requestedCount(String text) {
        String normalized = normalizeDigits(text);
        Matcher m = Pattern.compile("(?<!\\d)(\\d{1,3})(?!\\d)\\s*(?:টি|ta|ta memory|memor|মেমোরি|স্মৃতি)|(?:memor|মেমোরি).{0,10}?(?<!\\d)(\\d{1,3})(?!\\d)", Pattern.CASE_INSENSITIVE).matcher(normalized);
        if (m.find()) {
            String value = m.group(1) != null ? m.group(1) : m.group(2);
            return Math.max(1, Math.min(50, Integer.parseInt(value)));
        }
        return 20;
    }

    /** Converts Bangla digits to ASCII so counts work in both languages. */
    static String normalizeDigits(String text) {
        if (text == null) return null;
        StringBuilder sb = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (c >= '\u09E6' && c <= '\u09EF') sb.append((char) ('0' + (c - '\u09E6')));
            else sb.append(c);
        }
        return sb.toString();
    }

    private ZoneId zone(Long userId) {
        try {
            return ZoneId.of(preferenceService.getOrCreate(userId).getTimezone());
        } catch (Exception e) {
            return ZoneId.of("Asia/Dhaka");
        }
    }

    // ------------------------------------------------------------------ Memory

    List<AiMemory> memories(Long userId) {
        return memoryRepository.findByUserIdAndConfirmedTrueOrderByImportanceDescUpdatedAtDesc(userId);
    }

    List<MemoryConflict> memoryConflicts(List<AiMemory> memories) {
        List<MemoryConflict> conflicts = new ArrayList<>();
        for (int i = 0; i < memories.size(); i++) {
            for (int j = i + 1; j < memories.size(); j++) {
                AiMemory a = memories.get(i);
                AiMemory b = memories.get(j);
                if (!Objects.equals(a.getCategory(), b.getCategory())) continue;
                Map<String, String> first = facts(a.getContent());
                Map<String, String> second = facts(b.getContent());
                for (Map.Entry<String, String> entry : first.entrySet()) {
                    String other = second.get(entry.getKey());
                    if (other != null && !other.equalsIgnoreCase(entry.getValue())) {
                        boolean listLike = entry.getKey().matches(".*(skill|interest|project|prefer|like).*");
                        conflicts.add(new MemoryConflict(a, b, entry.getKey(), entry.getValue(), other, listLike));
                    }
                }
            }
        }
        return conflicts;
    }

    /** Extracts "Key: value" facts from a memory; values are compared only for identical keys. */
    private Map<String, String> facts(String content) {
        Map<String, String> out = new LinkedHashMap<>();
        if (content == null) return out;
        for (String part : content.split("[;\\n]")) {
            Matcher m = Pattern.compile("^\\s*([A-Za-z][A-Za-z /&-]{1,30}?)\\s*:\\s*(.+?)\\s*$").matcher(part);
            if (m.matches()) out.put(m.group(1).trim().toLowerCase(Locale.ROOT), m.group(2).trim());
        }
        return out;
    }

    private boolean conflicted(Long memoryId, List<MemoryConflict> conflicts) {
        return conflicts.stream().anyMatch(c -> c.a().getId().equals(memoryId) || c.b().getId().equals(memoryId));
    }

    /** Confidence is never HIGH without an explicit verification flag; missing metadata stays UNKNOWN. */
    private String confidence(AiMemory memory) {
        if (memory.getSource() == null || memory.getUpdatedAt() == null) return "UNKNOWN";
        if ("AI".equalsIgnoreCase(memory.getSource())) return "LOW";
        return memory.getLastConfirmedAt() != null ? "MEDIUM" : "LOW";
    }

    private String verification(AiMemory memory) {
        if (!memory.isConfirmed()) return "UNVERIFIED";
        if (memory.getSource() == null) return "UNKNOWN";
        return "AI".equalsIgnoreCase(memory.getSource()) ? "UNVERIFIED" : "USER_PROVIDED";
    }

    private static final Pattern HISTORICAL_MARKER = Pattern.compile(
            "\\b(previously|used to|formerly|no longer|in the past|back then|সাবেক|পূর্বে|আগে)\\b", Pattern.CASE_INSENSITIVE);

    private String validity(AiMemory memory, boolean conflicted) {
        // Conflict status always wins: a contradicted memory stays traceable as CONFLICTED.
        if (conflicted) return "CONFLICTED";
        if (memory.getUpdatedAt() == null) return "UNKNOWN";
        String content = memory.getContent() == null ? "" : memory.getContent();
        boolean historical = HISTORICAL_MARKER.matcher(content).find();
        // Freshness uses real evidence only: an explicit confirmation timestamp or the last update.
        boolean stale = memory.getLastConfirmedAt() == null
                && memory.getUpdatedAt().isBefore(Instant.now().minus(180, ChronoUnit.DAYS));
        if (historical) return "HISTORICAL";
        if (stale) return "OUTDATED";
        return "CURRENT";
    }

    private String memoryAudit(Long userId, int requested) {
        List<AiMemory> all = memories(userId);
        List<MemoryConflict> conflicts = memoryConflicts(all);
        List<AiMemory> selected = all.stream().limit(Math.max(1, Math.min(20, requested))).toList();
        StringBuilder sb = new StringBuilder("### Memory Accuracy Audit\n\n");
        sb.append("You asked for up to ").append(requested).append(" memories. Stored and confirmed: **").append(all.size())
                .append("**. Showing **").append(selected.size()).append("** distinct memories - no memory is invented to fill the list.\n\n");
        if (all.isEmpty()) {
            sb.append("Your memory database is empty. Say `Remember that …` or add memories in Settings → AI & integrations.\n\n");
        } else {
            sb.append("| # | ID | Memory | Category | Source | Updated | Importance | Confidence | Verification | Validity |\n");
            sb.append("|---|----|--------|----------|--------|---------|------------|------------|--------------|----------|\n");
            int i = 1;
            for (AiMemory memory : selected) {
                boolean conflicted = conflicted(memory.getId(), conflicts);
                sb.append("| ").append(i++).append(" | ").append(memory.getId()).append(" | ")
                        .append(escape(memory.getContent())).append(" | ").append(orUnknown(memory.getCategory())).append(" | ")
                        .append(orUnknown(memory.getSource())).append(" | ").append(memory.getUpdatedAt() == null ? "UNKNOWN" : memory.getUpdatedAt().toString().substring(0, 10))
                        .append(" | ").append(memory.getImportance()).append("/5 | ").append(confidence(memory)).append(" | ")
                        .append(verification(memory)).append(" | ").append(validity(memory, conflicted)).append(" |\n");
            }
            sb.append("\n");
        }
        sb.append("Classification rules: CURRENT = confirmed and recently updated; HISTORICAL = content explicitly says previous/old; OUTDATED = not confirmed for 180+ days; CONFLICTED = contradicts another memory; UNVERIFIED = created by the AI or not confirmed; UNKNOWN = missing metadata. Confidence is never HIGH without an explicit verification step.\n\n");
        sb.append("Duplicates: ").append(duplicates(all).size()).append(" group(s) detected (originals are never deleted).\n");
        sb.append("Conflicts: ").append(conflicts.size()).append(" detected. Ask for a contradiction audit for details.");
        return sb.toString();
    }

    private List<List<AiMemory>> duplicates(List<AiMemory> memories) {
        Map<String, List<AiMemory>> byKey = new LinkedHashMap<>();
        for (AiMemory memory : memories) {
            String key = memory.getContent() == null ? "" : memory.getContent().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
            byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(memory);
        }
        return byKey.values().stream().filter(group -> group.size() > 1).toList();
    }

    // ------------------------------------------------------------------ Profile

    private String personalProfile(Long userId) {
        List<AiMemory> all = memories(userId);
        Map<String, List<AiMemory>> byCategory = all.stream()
                .collect(Collectors.groupingBy(m -> m.getCategory() == null ? "GENERAL" : m.getCategory().toUpperCase(Locale.ROOT), LinkedHashMap::new, Collectors.toList()));
        PersonalProfile profile = profileRepository.findByUserId(userId).stream().findFirst().orElse(null);
        StringBuilder sb = new StringBuilder("### Personal Profile\n\n_Built from your stored profile and memory records only; missing information stays missing._\n\n");

        sb.append("**1. Personal Information**\n");
        if (profile != null) {
            sb.append("- Name: ").append(orUnknown(firstNonNull(profile.getPreferredName(), null))).append("\n");
            sb.append("- Location: ").append(join(profile.getCity(), profile.getCountry())).append("\n");
        }
        appendMemories(sb, byCategory.getOrDefault("PERSONAL", List.of()));
        appendMemoriesQuiet(sb, byCategory.getOrDefault("IDENTITY", List.of()));
        sb.append("- Sensitive identifiers: profile identifiers (phone, date of birth, blood group, addresses) are hidden from this summary; saved memories are shown as stored and remain reviewable in Settings.\n\n");

        sb.append("**2. Education**\n");
        if (profile != null) {
            sb.append("- Institution: ").append(join(profile.getInstitution(), profile.getDepartment())).append("\n");
            sb.append("- Semester: ").append(orUnknown(profile.getSemester())).append(" · Target GPA: ").append(profile.getTargetGpa() == null ? "UNKNOWN" : profile.getTargetGpa()).append(" (target, not current GPA)\n");
        }
        appendMemoriesQuiet(sb, byCategory.getOrDefault("EDUCATION", List.of()));
        sb.append("- Subjects stored: ").append(subjectRepository.findByUserId(userId).size())
                .append(" · Exams stored: ").append(examRepository.findByUserId(userId).size()).append("\n\n");

        sb.append("**3. Career**\n");
        if (profile != null) {
            sb.append("- Current position: ").append(orUnknown(profile.getCurrentPosition())).append(" at ").append(orUnknown(profile.getCurrentCompany())).append("\n");
            sb.append("- Career goal: ").append(orUnknown(profile.getCareerGoal())).append("\n");
        }
        appendMemories(sb, byCategory.getOrDefault("CAREER", List.of()));
        sb.append("\n");

        sb.append("**4. Skills**\n");
        appendMemories(sb, byCategory.getOrDefault("TECHNOLOGY", List.of()));
        appendMemoriesQuiet(sb, byCategory.getOrDefault("TECHNICAL", List.of()));
        appendMemoriesQuiet(sb, byCategory.getOrDefault("LEARNING", List.of()));
        appendMemoriesQuiet(sb, byCategory.getOrDefault("PREFERENCES", List.of()));
        sb.append("\n");

        sb.append("**5. Projects**\n");
        appendMemories(sb, byCategory.getOrDefault("PROJECTS", List.of()));
        sb.append("\n");

        sb.append("**6. Financial Goals**\n");
        List<SavingsGoal> savings = savingsRepository.findByUserId(userId);
        sb.append("- Savings goals: ").append(savings.size()).append("\n");
        savings.stream().limit(8).forEach(goal -> sb.append("  - ").append(goal.getName()).append(": current ").append(goal.getCurrentAmount()).append(" / target ").append(goal.getTargetAmount()).append("\n"));
        sb.append("- Budgets stored: ").append(budgetRepository.findByUserId(userId).size()).append("\n");
        appendMemoriesQuiet(sb, byCategory.getOrDefault("FINANCE", List.of()));
        sb.append("\n");

        sb.append("**7. Health Goals**\n");
        try {
            HealthOverview health = healthOverviewController.overview(null, new com.lifora.api.security.AuthUser(userId, "", "USER", false));
            sb.append("- Water today: ").append(health.waterMl()).append(" / ").append(health.waterGoalMl()).append(" ml · workouts today: ").append(health.workoutsCompleted()).append("\n");
        } catch (Exception e) {
            sb.append("- Health overview unavailable right now.\n");
        }
        sb.append("- Body weight records: NOT STORED in the health module (profile values are hidden).\n");
        appendMemoriesQuiet(sb, byCategory.getOrDefault("HEALTH", List.of()));
        sb.append("\n");

        sb.append("**8. Family Context**\n");
        if (profile == null || (profile.getFatherName() == null && profile.getMotherName() == null && profile.getEmergencyContact() == null)) {
            sb.append("- Not stored in the profile.\n");
        } else {
            sb.append("- Family details are stored (father, mother, sibling, emergency contact) and are hidden from this summary. Open Settings → Personal profile to view them.\n");
        }
        appendMemoriesQuiet(sb, byCategory.getOrDefault("FAMILY", List.of()));
        appendMemoriesQuiet(sb, byCategory.getOrDefault("SOCIAL", List.of()));
        sb.append("\n");

        sb.append("**9. Long-term Plans**\n");
        goalRepository.findByUserId(userId).stream().filter(g -> "ACTIVE".equalsIgnoreCase(g.getStatus())).limit(6)
                .forEach(g -> sb.append("- ").append(g.getTitle()).append(" (").append(orUnknown(g.getStatus())).append(")").append("\n"));
        appendMemoriesQuiet(sb, byCategory.getOrDefault("GOALS", List.of()));
        if (goalRepository.findByUserId(userId).isEmpty()) sb.append("- No goals stored.\n");
        sb.append("\n_").append(all.size()).append(" memories used; profile data from your Personal profile._");
        return sb.toString();
    }

    private void appendMemoriesQuiet(StringBuilder sb, List<AiMemory> memories) {
        memories.stream().limit(4).forEach(m -> sb.append("- ").append(m.getContent())
                .append(" _(").append(orUnknown(m.getCategory())).append(")_\n"));
    }

    private void appendMemories(StringBuilder sb, List<AiMemory> memories) {
        if (memories.isEmpty()) {
            sb.append("- No memories stored in this category.\n");
            return;
        }
        memories.stream().limit(6).forEach(m -> sb.append("- ").append(m.getContent()).append(" _(").append(orUnknown(m.getCategory())).append(")_\n"));
    }

    // ------------------------------------------------------------------ Contradictions

    private String contradictionAudit(Long userId) {
        List<AiMemory> all = memories(userId);
        List<MemoryConflict> conflicts = memoryConflicts(all);
        LocalDate today = LocalDate.now(zone(userId));
        StringBuilder sb = new StringBuilder("### Contradiction Audit\n\n_Read-only: nothing was changed or resolved automatically._\n\n");
        sb.append("**Personal memories** - ").append(conflicts.size()).append(" conflict(s)\n");
        for (MemoryConflict c : conflicts) {
            sb.append("- Field `").append(c.field()).append("`: \"").append(c.valueA()).append("\" (memory #").append(c.a().getId())
                    .append(", source ").append(orUnknown(c.a().getSource())).append(", ").append(stamp(c.a().getUpdatedAt())).append(")")
                    .append(" vs \"").append(c.valueB()).append("\" (memory #").append(c.b().getId())
                    .append(", source ").append(orUnknown(c.b().getSource())).append(", ").append(stamp(c.b().getUpdatedAt())).append(")")
                    .append(" · can both be true: ").append(c.canBothBeTrue() ? "yes" : "no").append(" · needs your confirmation: yes\n");
        }
        if (conflicts.isEmpty()) sb.append("- No conflicting memory records found.\n");

        sb.append("\n**Goals**\n");
        List<Goal> goals = goalRepository.findByUserId(userId);
        int goalIssues = 0;
        for (Goal goal : goals) {
            if ("COMPLETED".equalsIgnoreCase(goal.getStatus()) && goal.getTargetValue() != null && goal.getCurrentValue() != null
                    && goal.getCurrentValue().compareTo(goal.getTargetValue()) < 0) {
                sb.append("- Goal #").append(goal.getId()).append(" \"").append(goal.getTitle()).append("\" is COMPLETED but progress is ")
                        .append(goal.getCurrentValue()).append("/").append(goal.getTargetValue()).append(" · needs confirmation\n");
                goalIssues++;
            }
        }
        Map<String, List<Goal>> byTitle = goals.stream().collect(Collectors.groupingBy(g -> g.getTitle().toLowerCase(Locale.ROOT)));
        for (Map.Entry<String, List<Goal>> entry : byTitle.entrySet()) {
            if (entry.getValue().size() > 1) {
                sb.append("- Duplicate goal title \"").append(entry.getValue().get(0).getTitle()).append("\" with ids ")
                        .append(entry.getValue().stream().map(Goal::getId).toList()).append(" · needs confirmation\n");
                goalIssues++;
            }
        }
        if (goalIssues == 0) sb.append("- No goal contradictions found.\n");

        sb.append("\n**Academics**\n");
        int academicIssues = 0;
        for (AcademicExam exam : examRepository.findByUserId(userId)) {
            if (exam.getExamDate() != null && exam.getExamDate().isBefore(today)
                    && exam.getScore() == null && (exam.getStatus() == null || exam.getStatus().equalsIgnoreCase("UPCOMING"))) {
                sb.append("- Exam \"").append(exam.getTitle()).append("\" was scheduled for ").append(exam.getExamDate())
                        .append(" but has no result and is still marked ").append(exam.getStatus()).append(" - status UNKNOWN, needs confirmation\n");
                academicIssues++;
            }
        }
        if (academicIssues == 0) sb.append("- No exam status inconsistencies found.\n");

        sb.append("\n**Habits & routines**\n");
        List<HabitOverview> habits = habitService.overview(userId, null, null);
        int habitIssues = 0;
        for (HabitOverview habit : habits) {
            if (habit.bestStreak() < habit.currentStreak()) {
                sb.append("- Habit \"").append(habit.habit().getName()).append("\" has current streak ").append(habit.currentStreak())
                        .append(" > best streak ").append(habit.bestStreak()).append(" · impossible, needs confirmation\n");
                habitIssues++;
            }
        }
        if (habitIssues == 0) sb.append("- No habit streak contradictions found.\n");
        sb.append("- Habit completion and routine completion are different metrics and are not contradictory: a routine item can be done without any habit being checked in.\n");

        sb.append("\n**Finance**\n");
        Map<String, Long> budgetKeys = budgetRepository.findByUserId(userId).stream()
                .collect(Collectors.groupingBy(b -> b.getMonth() + ":" + b.getCategoryId(), Collectors.counting()));
        long duplicateBudgets = budgetKeys.values().stream().filter(count -> count > 1).count();
        savingsRepository.findByUserId(userId).stream().filter(g -> g.getCurrentAmount() != null && g.getTargetAmount() != null && g.getCurrentAmount().compareTo(g.getTargetAmount()) > 0)
                .forEach(g -> sb.append("- Savings goal \"").append(g.getName()).append("\" has current ").append(g.getCurrentAmount())
                        .append(" above target ").append(g.getTargetAmount()).append(" · over target (not necessarily an error)\n"));
        sb.append("- Duplicate budgets for the same category and month: ").append(duplicateBudgets).append("\n");
        sb.append("- Previous-month vs current-month budgets are historical records, not conflicts.\n");

        sb.append("\n**Health**\n- Previous vs current body weight: NOT AVAILABLE (no body-weight records are stored).\n- Previous vs current fitness goals: NOT AVAILABLE as a history; only the current goals exist.\n");

        sb.append("\n**Career**\n- Completed vs active projects: separate statuses, not a conflict. Previous career plans exist only as memories and are compared above.\n");
        return sb.toString();
    }

    // ------------------------------------------------------------------ Privacy

    private String privacyAudit(Long userId) {
        PersonalProfile profile = profileRepository.findByUserId(userId).stream().findFirst().orElse(null);
        List<AiMemory> memories = memories(userId);
        List<Transaction> transactions = transactionRepository.findByUserId(userId);
        StringBuilder sb = new StringBuilder("### Privacy Audit\n\n_Categories and protection status only - no sensitive values are shown._\n\n");
        sb.append("**Stored sensitive categories**\n");
        sb.append("| Category | Records | Examples of what is stored |\n|---|---|---|\n");
        sb.append("| Personal identifiers | ").append(profile == null ? 0 : countPresent(profile.getPhone(), profile.getDateOfBirth() == null ? null : "dob", profile.getBloodGroup(), profile.getNationality())).append(" fields | phone, date of birth, blood group, nationality |\n");
        sb.append("| Location information | ").append(profile == null ? 0 : countPresent(profile.getCity(), profile.getCountry(), profile.getPresentAddress(), profile.getPermanentAddress())).append(" fields | city, country, addresses |\n");
        sb.append("| Family information | ").append(profile == null ? 0 : countPresent(profile.getFatherName(), profile.getFatherPhone(), profile.getMotherName(), profile.getMotherPhone(), profile.getEmergencyContact(), profile.getSiblingName())).append(" fields | family names, phones, emergency contact |\n");
        sb.append("| Health information | ").append(memories.stream().filter(m -> "HEALTH".equalsIgnoreCase(m.getCategory())).count()).append(" memories + tracking | workouts, meals, water, sleep |\n");
        sb.append("| Financial information | ").append(transactions.size()).append(" transactions | amounts, categories, descriptions |\n");
        sb.append("| Assistant memories | ").append(memories.size()).append(" memories | ").append(memories.stream().map(m -> m.getCategory() == null ? "GENERAL" : m.getCategory()).distinct().limit(8).collect(Collectors.joining(", "))).append(" |\n\n");
        sb.append("**Protection status**\n");
        sb.append("- Access control: every record is owner-scoped; other accounts cannot read or change it (verified by integration tests).\n");
        sb.append("- Passwords: stored as BCrypt hashes, never plaintext.\n");
        sb.append("- AI provider API keys: AES-256-GCM encrypted at rest, masked in every API response, never logged.\n");
        sb.append("- Session: HttpOnly, SameSite=Lax cookie with Secure flag in production, plus a CSRF header check.\n");
        sb.append("- Transport: HTTPS only; HSTS enabled.\n");
        sb.append("- Logs: request logs contain method/path/status only - no bodies, credentials or query strings.\n");
        sb.append("- AI prompts: only the owner's relevant memories and profile context are sent, and only when an external provider is used.\n\n");
        sb.append("**Risk notes**\n");
        sb.append("- Encrypted database backups contain all data; they are private artifacts with 3-day retention.\n");
        sb.append("- The desktop app stores its session token in Windows Credential Manager.\n");
        sb.append("- Deleted account data is removed by the account deletion flow; export is available before deletion.\n");
        return sb.toString();
    }

    private int countPresent(String... values) {
        int count = 0;
        for (String value : values) if (value != null && !value.isBlank()) count++;
        return count;
    }

    // ------------------------------------------------------------------ AI runtime

    private String aiReliability(Long userId) {
        Map<String, Object> d = diagnosticsService.diagnostics(userId);
        StringBuilder sb = new StringBuilder("### AI Reliability Diagnostics\n\n_Real runtime data - nothing is fabricated._\n\n");
        sb.append("- Active provider: **").append(orUnknown((String) d.get("activeProvider"))).append("**\n");
        sb.append("- Active model: `").append(orUnknown((String) d.get("activeModel"))).append("`\n");
        sb.append("- Active health: ").append(d.get("activeHealth")).append("\n");
        sb.append("- Configured providers: ").append(d.get("configuredProviders")).append(" · available now: ").append(d.get("availableProviders")).append("\n");
        sb.append("- Free-only policy: ").append(Boolean.TRUE.equals(d.get("freeOnly")) ? "enforced" : "OFF").append("\n");
        sb.append("- Automatic provider switching: ").append(Boolean.TRUE.equals(d.get("autoProviderSwitch")) ? "on" : "off")
                .append(" · automatic model switching: ").append(Boolean.TRUE.equals(d.get("autoModelSwitch")) ? "on" : "off").append("\n");
        sb.append("- Current fallback: ").append(d.get("fallback")).append("\n");
        sb.append("- Local AI engine: ").append(Boolean.TRUE.equals(d.get("localAvailable")) ? "available" : "unavailable").append("\n");
        sb.append("- Last failure reason: ").append(orUnknown(String.valueOf(d.get("lastFailureReason")))).append("\n\n");
        sb.append("**Provider health**\n\n| Provider | Priority | Health | Free models | Last success |\n|---|---|---|---|---|\n");
        for (Object entry : (List<?>) d.get("providers")) {
            Map<?, ?> provider = (Map<?, ?>) entry;
            sb.append("| ").append(provider.get("provider")).append(" | ").append(provider.get("priority")).append(" | ")
                    .append(provider.get("health")).append(" | ").append(provider.get("freeModels")).append(" | ")
                    .append(provider.get("lastSuccessAt") == null ? "Never" : stamp((Instant) provider.get("lastSuccessAt"))).append(" |\n");
        }
        Object last = d.get("lastFailover");
        if (last instanceof Map<?, ?> event) {
            sb.append("\n**Last failover** · ").append(stamp((Instant) event.get("createdAt"))).append(": ")
                    .append(event.get("fromProvider")).append(" → ").append(event.get("toProvider"))
                    .append(" (").append(event.get("reason")).append(")\n");
        } else {
            sb.append("\nNo automatic failover has been recorded yet.\n");
        }
        sb.append("\n").append(d.get("quotaNote")).append("\n");
        return sb.toString();
    }

    // ------------------------------------------------------------------ Language

    private String languageConsistency(Long userId) {
        String lang = preferenceService.getOrCreate(userId).getInterfaceLanguage();
        int habits = habitService.overview(userId, null, null).size();
        return "### Language Consistency\n\n"
                + "- Interface language now: **" + ("bn".equalsIgnoreCase(lang) ? "Bangla (bn)" : "English (en)") + "**.\n"
                + "- Facts come from the same data services regardless of language; only the presentation changes.\n"
                + "- Example fact, computed once: habits stored = " + habits + " (same number in Bangla and English).\n"
                + "- Bangla requests are routed to the same handlers using Bangla keyword aliases (প্রোফাইল, স্মৃতি, দ্বন্দ্ব, গোপনীয়তা, নির্ভরযোগ্যতা, অভ্যাস, রুটিন, লক্ষ্য, পরীক্ষা).\n"
                + "- Dates and numbers are rendered with the same underlying values; the interface may format them for the selected language.\n"
                + "- Confidence and validity labels are derived from metadata, not from the language of the question.\n";
    }

    // ------------------------------------------------------------------ Habits & routines

    private String habitRoutineReport(Long userId) {
        LocalDate today = LocalDate.now(zone(userId));
        List<HabitOverview> habits = habitService.overview(userId, null, null);
        long completed = habits.stream().filter(HabitOverview::todayCompleted).count();
        long pending = habits.size() - completed;
        StringBuilder sb = new StringBuilder("### Habit Report\n\n");
        sb.append("- Total habits: ").append(habits.size()).append("\n");
        sb.append("- Completed today: ").append(completed).append("\n");
        sb.append("- Pending today: ").append(pending).append("\n");
        sb.append("- Current streak: ").append(habits.stream().mapToInt(HabitOverview::currentStreak).max().orElse(0)).append(" (best habit)\n");
        sb.append("- Best streak: ").append(habits.stream().mapToInt(HabitOverview::bestStreak).max().orElse(0)).append("\n");
        sb.append("- Consistency: ").append(habits.isEmpty() ? "n/a" : String.format(Locale.ROOT, "%.1f", habits.stream().mapToDouble(HabitOverview::completionRate).average().orElse(0))).append("% average\n");
        if (!habits.isEmpty()) {
            sb.append("\n| Habit | Done today | Current streak | Best streak | Consistency |\n|---|---|---|---|---|\n");
            for (HabitOverview habit : habits) {
                sb.append("| ").append(escape(habit.habit().getName())).append(" | ").append(habit.todayCompleted() ? "yes" : "no")
                        .append(" | ").append(habit.currentStreak()).append(" | ").append(habit.bestStreak())
                        .append(" | ").append(habit.completionRate()).append("% |\n");
            }
        }
        HabitOverview strongest = habits.stream().max(Comparator.comparingDouble(HabitOverview::completionRate)).orElse(null);
        sb.append("\n**Insight:** ");
        if (strongest == null || strongest.completionRate() <= 0) {
            sb.append("No habit currently has a measurable consistency advantage.\n");
        } else {
            sb.append("\"").append(escape(strongest.habit().getName())).append("\" has the highest consistency at ").append(strongest.completionRate()).append("%.\n");
        }

        List<TodayItem> items = routineService.today(userId, today);
        long doneItems = items.stream().filter(i -> "DONE".equalsIgnoreCase(i.status()) || "COMPLETED".equalsIgnoreCase(i.status())).count();
        long skipped = items.stream().filter(i -> "SKIPPED".equalsIgnoreCase(i.status())).count();
        long pendingItems = items.size() - doneItems - skipped;
        sb.append("\n### Routine Report · ").append(today).append("\n\n");
        sb.append("- Scheduled items: ").append(items.size()).append("\n");
        sb.append("- Completed items: ").append(doneItems).append("\n");
        sb.append("- Pending items: ").append(pendingItems).append("\n");
        sb.append("- Skipped items: ").append(skipped).append("\n");
        sb.append("- Completion: ").append(items.isEmpty() ? "n/a" : String.format(Locale.ROOT, "%.1f", doneItems * 100.0 / items.size())).append("%\n\n");
        sb.append("_Habits and routines are separate records: completing a routine item is never counted as a habit check-in._");
        return sb.toString();
    }

    // ------------------------------------------------------------------ Goals

    private String goalIntelligence(Long userId) {
        List<Goal> goals = goalRepository.findByUserId(userId);
        StringBuilder sb = new StringBuilder("### Goal Intelligence\n\n");
        if (goals.isEmpty()) {
            sb.append("No goals stored. Add goals in Personal Development or through the assistant.\n");
            return sb.toString();
        }
        sb.append("| ID | Goal | Status | Progress | Target | Unit | Deadline | Priority | Related tasks | Progress method |\n");
        sb.append("|---|---|---|---|---|---|---|---|---|---|\n");
        for (Goal goal : goals) {
            String status = normalizeGoalStatus(goal.getStatus());
            double pct = progressPercent(goal);
            sb.append("| ").append(goal.getId()).append(" | ").append(escape(goal.getTitle())).append(" | ").append(status)
                    .append(" | ").append(goal.getCurrentValue() == null ? "UNKNOWN" : num(goal.getCurrentValue())).append(" | ")
                    .append(goal.getTargetValue() == null ? "UNKNOWN" : num(goal.getTargetValue())).append(" | ").append(orUnknown(goal.getUnit()))
                    .append(" | ").append(goal.getTargetDate() == null ? "UNKNOWN" : goal.getTargetDate())
                    .append(" | UNKNOWN (not stored) | NOT LINKED (tasks have no goal field) | ").append(String.format(Locale.ROOT, "%.1f", pct)).append("%")
                    .append(" |\n");
        }
        sb.append("\n**Weight / range goals**\n");
        boolean rangeFound = false;
        for (Goal goal : goals) {
            Matcher range = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*[-–]\\s*(\\d+(?:\\.\\d+)?)\\s*(kg|cm|%)?", Pattern.CASE_INSENSITIVE).matcher(goal.getTitle() == null ? "" : goal.getTitle());
            if (range.find()) {
                rangeFound = true;
                double rangePct = progressPercent(goal);
                sb.append("- Goal #").append(goal.getId()).append(": title range **").append(range.group(1)).append("–").append(range.group(2)).append(range.group(3) == null ? "" : " " + range.group(3))
                        .append("** preserved. Stored progress target: **").append(num(goal.getTargetValue())).append("** ").append(orUnknown(goal.getUnit()))
                        .append(" (a single number chosen when the goal was created - not silently replaced here). Progress ").append(num(goal.getCurrentValue()))
                        .append("/").append(num(goal.getTargetValue())).append(" = ").append(String.format(Locale.ROOT, "%.1f", rangePct)).append("%. Direction (gain/loss) is not stored, so the percentage may not reflect desirability for weight goals.\n");
            }
        }
        if (!rangeFound) sb.append("- No range-based goal titles found.\n");
        sb.append("\nStatus values come from the stored record. Priority, milestones and related tasks are reported as UNKNOWN/NOT LINKED because LIFORA does not store them - they are not invented.\n");
        return sb.toString();
    }

    private String normalizeGoalStatus(String status) {
        if (status == null || status.isBlank()) return "UNKNOWN";
        String upper = status.toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "ACTIVE", "IN_PROGRESS", "COMPLETED", "PAUSED", "CANCELLED", "LONG_TERM" -> upper;
            default -> "UNKNOWN (" + status + ")";
        };
    }

    private String num(java.math.BigDecimal value) {
        return value == null ? "UNKNOWN" : value.stripTrailingZeros().toPlainString();
    }

    private double progressPercent(Goal goal) {
        if (goal.getTargetValue() == null || goal.getTargetValue().signum() <= 0 || goal.getCurrentValue() == null) return 0;
        return Math.min(100, goal.getCurrentValue().doubleValue() * 100.0 / goal.getTargetValue().doubleValue());
    }

    // ------------------------------------------------------------------ Academics

    private String academicIntelligence(Long userId) {
        LocalDate today = LocalDate.now(zone(userId));
        LocalTime now = LocalTime.now(zone(userId));
        List<AcademicSubject> subjects = subjectRepository.findByUserId(userId);
        List<AcademicExam> exams = examRepository.findByUserId(userId);
        List<AcademicAssignment> assignments = assignmentRepository.findByUserId(userId);
        StringBuilder sb = new StringBuilder("### Academic Intelligence · ").append(today).append("\n\n");

        sb.append("**Current status**\n");
        List<AcademicSubject> current = subjects.stream().filter(AcademicSubject::isActive).toList();
        if (current.isEmpty()) sb.append("- No active subjects stored.\n");
        for (AcademicSubject subject : current) {
            sb.append("- ").append(subject.getName()).append(" · semester ").append(orUnknown(subject.getSemester())).append(" · target grade ").append(orUnknown(subject.getTargetGrade())).append("\n");
        }
        sb.append("\n**Semester history**\n");
        Map<String, Long> semesters = subjects.stream().filter(s -> s.getSemester() != null)
                .collect(Collectors.groupingBy(AcademicSubject::getSemester, TreeMap::new, Collectors.counting()));
        if (semesters.isEmpty()) sb.append("- No semester data stored.\n");
        semesters.forEach((semester, count) -> sb.append("- ").append(semester).append(": ").append(count).append(" subject(s)\n"));

        sb.append("\n**Exams**\n| Exam | Date | Derived status | Result |\n|---|---|---|---|\n");
        for (AcademicExam exam : exams.stream().sorted(Comparator.comparing(AcademicExam::getExamDate, Comparator.nullsLast(Comparator.naturalOrder()))).toList()) {
            sb.append("| ").append(escape(exam.getTitle())).append(" | ").append(exam.getExamDate()).append(" | ")
                    .append(examStatus(exam, today, now)).append(" | ")
                    .append(exam.getScore() == null ? "NOT RECORDED" : exam.getScore() + (exam.getTotalMarks() == null ? "" : "/" + exam.getTotalMarks())).append(" |\n");
        }
        sb.append("\n**Upcoming exams**\n");
        List<AcademicExam> upcoming = exams.stream().filter(e -> e.getExamDate() != null && !e.getExamDate().isBefore(today)).sorted(Comparator.comparing(AcademicExam::getExamDate)).toList();
        if (upcoming.isEmpty()) sb.append("- None.\n");
        upcoming.forEach(e -> sb.append("- ").append(e.getTitle()).append(" · ").append(e.getExamDate()).append(" (").append(ChronoUnit.DAYS.between(today, e.getExamDate())).append(" day(s))\n"));

        sb.append("\n**Assignments**\n");
        if (assignments.isEmpty()) sb.append("- None stored.\n");
        assignments.stream().sorted(Comparator.comparing(AcademicAssignment::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))).limit(10)
                .forEach(a -> sb.append("- ").append(a.getTitle()).append(" · due ").append(a.getDueDate() == null ? "UNKNOWN" : a.getDueDate()).append(" · ").append(orUnknown(a.getStatus())).append("\n"));

        sb.append("\n**Results and GPA**\n");
        long results = exams.stream().filter(e -> e.getScore() != null).count();
        sb.append("- Exam scores recorded: ").append(results).append("\n");
        sb.append("- CGPA/GPA: NOT AVAILABLE - LIFORA does not store GPA. A target GPA in your profile is a goal, not your current GPA.\n");
        sb.append("\n_A past exam date alone does not mean the exam was completed: without a recorded result its status stays UNKNOWN._\n");
        return sb.toString();
    }

    String examStatus(AcademicExam exam, LocalDate today, LocalTime now) {
        String stored = exam.getStatus() == null ? "" : exam.getStatus().toUpperCase(Locale.ROOT);
        if (Set.of("COMPLETED", "CANCELLED", "MISSED").contains(stored)) return stored;
        if (exam.getExamDate() == null) return "UNKNOWN";
        if (exam.getExamDate().isAfter(today)) return "SCHEDULED";
        if (exam.getExamDate().equals(today)) {
            if (exam.getStartTime() != null && exam.getDurationMinutes() != null) {
                LocalTime end = exam.getStartTime().plusMinutes(exam.getDurationMinutes());
                if (now.isBefore(exam.getStartTime())) return "DUE_TODAY";
                if (!now.isAfter(end)) return "IN_PROGRESS";
            }
            return "DUE_TODAY";
        }
        if (exam.getScore() != null) return "COMPLETED (result recorded)";
        return "UNKNOWN (date passed, no result recorded)";
    }

    // ------------------------------------------------------------------ Unknown information

    private String unknownInformation(Long userId) {
        LocalDate today = LocalDate.now(zone(userId));
        List<Transaction> transactions = transactionRepository.findByUserId(userId);
        List<AcademicExam> exams = examRepository.findByUserId(userId).stream()
                .filter(e -> e.getScore() != null && e.getExamDate() != null)
                .sorted(Comparator.comparing(AcademicExam::getExamDate).reversed()).toList();
        int studyMinutes = studySessionRepository.findByUserId(userId).stream()
                .filter(s -> s.isCompleted() && today.equals(s.getSessionDate())).mapToInt(StudySession::getDurationMinutes).sum();
        PersonalProfile profile = profileRepository.findByUserId(userId).stream().findFirst().orElse(null);
        SavingsGoal emergency = savingsRepository.findByUserId(userId).stream()
                .filter(g -> g.getName() != null && g.getName().toLowerCase(Locale.ROOT).contains("emergency")).findFirst().orElse(null);
        boolean hasIncomeTransactions = transactions.stream().anyMatch(t -> "INCOME".equalsIgnoreCase(t.getType()));

        StringBuilder sb = new StringBuilder("### Reliable Answer Check\n\n_Only values backed by stored data are shown; anything else is UNKNOWN/NOT AVAILABLE._\n\n");
        sb.append("| Question | Answer | Where it comes from |\n|---|---|---|\n");
        sb.append("| Current income | UNKNOWN | ").append(hasIncomeTransactions ? "Income transactions exist, but no current income figure is stored (do not substitute transactions or budgets)." : "Nothing stored.").append(" |\n");
        sb.append("| Bank balance | UNKNOWN | No bank account is connected.").append(" |\n");
        sb.append("| Latest exam result | ").append(exams.isEmpty() ? "NOT AVAILABLE" : escape(exams.get(0).getTitle()) + ": " + exams.get(0).getScore() + (exams.get(0).getTotalMarks() == null ? "" : "/" + exams.get(0).getTotalMarks()) + " on " + exams.get(0).getExamDate()).append(" | Academic exam records. |\n");
        sb.append("| Current CGPA | UNKNOWN | GPA is not stored").append(profile != null && profile.getTargetGpa() != null ? " (the profile has a target GPA, which is not the current GPA)" : "").append(". |\n");
        sb.append("| Latest GitHub commit | NOT AVAILABLE | Only the public repository list is connected, not commit history. |\n");
        sb.append("| Daily study hours | ").append(studyMinutes > 0 ? studyMinutes + " minutes logged today" : "UNKNOWN").append(" | Study sessions logged today").append(" |\n");
        sb.append("| Current emergency fund | ").append(emergency == null ? "UNKNOWN (no emergency fund goal exists)" : emergency.getCurrentAmount() + " saved of " + emergency.getTargetAmount() + " target").append(" | Savings goals |\n");
        sb.append("\n**Why some answers are UNKNOWN**: LIFORA never substitutes a related number (a budget for income, a target for a balance, a historical GPA for the current one, planned hours for actual hours) and never invents a value.\n");
        sb.append("**Data classes**: database data (shown above where available), connected external data (GitHub repositories only), unavailable data (everything marked UNKNOWN/NOT AVAILABLE).\n");
        return sb.toString();
    }

    // ------------------------------------------------------------------ Multi-intent

    private static final java.util.Map<String, String> DOMAIN_PATTERNS = new java.util.LinkedHashMap<>();
    static {
        DOMAIN_PATTERNS.put("education", "educat|academic|study|studying|exam|subject|semester|assignment|শিক্ষা|একাডেমিক|পড়াশোনা|পরীক্ষা|সেমিস্টার");
        DOMAIN_PATTERNS.put("career", "career|job|skills?|ক্যারিয়ার|চাকরি|দক্ষতা");
        DOMAIN_PATTERNS.put("projects", "projects?|প্রকল্প");
        DOMAIN_PATTERNS.put("finance", "financ|budget|savings?|money|income|expense|আর্থিক|অর্থ|বাজেট|সঞ্চয়");
        DOMAIN_PATTERNS.put("health", "health|fitness|workout|sleep|স্বাস্থ্য|ফিটনেস|ঘুম");
        DOMAIN_PATTERNS.put("goals", "\\bgoals?\\b|লক্ষ্য");
        DOMAIN_PATTERNS.put("habits", "habits?|routines?|অভ্যাস|রুটিন");
        DOMAIN_PATTERNS.put("personal", "personal profile|about me|profile|প্রোফাইল|ব্যক্তিগত");
    }

    /** Ordered, distinct domains mentioned in the request (habits and routines count as one). */
    List<String> detectDomains(String text) {
        List<String> domains = new ArrayList<>();
        for (Map.Entry<String, String> entry : DOMAIN_PATTERNS.entrySet()) {
            if (Pattern.compile(entry.getValue(), Pattern.CASE_INSENSITIVE).matcher(text).find()) domains.add(entry.getKey());
        }
        return domains;
    }

    private String multiDomainReport(Long userId, List<String> domains, String request) {
        LocalDate today = LocalDate.now(zone(userId));
        StringBuilder sb = new StringBuilder("### Combined Analysis · ").append(today).append("\n\n");
        sb.append("_Original request: ").append(shorten(request, 200)).append("_\n\n");
        List<String> summary = new ArrayList<>();

        for (String domain : domains) {
            switch (domain) {
                case "education" -> {
                    List<AcademicSubject> subjects = subjectRepository.findByUserId(userId);
                    long active = subjects.stream().filter(AcademicSubject::isActive).count();
                    List<AcademicExam> exams = examRepository.findByUserId(userId).stream()
                            .filter(e -> e.getExamDate() != null && !e.getExamDate().isBefore(today))
                            .sorted(Comparator.comparing(AcademicExam::getExamDate)).toList();
                    int study = studySessionRepository.findByUserId(userId).stream()
                            .filter(s -> s.isCompleted() && s.getSessionDate() != null && !s.getSessionDate().isBefore(today.minusDays(6)))
                            .mapToInt(StudySession::getDurationMinutes).sum();
                    sb.append("#### Education\n");
                    sb.append("- Subjects: ").append(subjects.size()).append(" (").append(active).append(" active)\n");
                    sb.append("- Upcoming exams: ").append(exams.size()).append(exams.isEmpty() ? "" : " · next: " + exams.get(0).getTitle() + " on " + exams.get(0).getExamDate()).append("\n");
                    sb.append("- Study in the last 7 days: ").append(study).append(" minutes\n");
                    if (subjects.isEmpty() && exams.isEmpty()) sb.append("- UNKNOWN: no academic records stored\n");
                    summary.add("education: " + subjects.size() + " subjects, " + exams.size() + " upcoming exams, " + study + " study minutes (7d)");
                }
                case "career" -> {
                    List<com.lifora.api.career.CareerGoal> goals = careerGoalRepository.findByUserId(userId);
                    List<com.lifora.api.career.CareerSkill> skills = careerSkillRepository.findByUserId(userId);
                    List<com.lifora.api.career.JobApplication> applications = jobApplicationRepository.findByUserId(userId);
                    sb.append("#### Career\n");
                    sb.append("- Career goals: ").append(goals.size()).append(" (").append(goals.stream().filter(g -> "ACTIVE".equalsIgnoreCase(g.getStatus())).count()).append(" active)\n");
                    sb.append("- Skills tracked: ").append(skills.size()).append("\n");
                    sb.append("- Job applications: ").append(applications.size()).append("\n");
                    if (goals.isEmpty() && skills.isEmpty() && applications.isEmpty()) sb.append("- UNKNOWN: no career records stored\n");
                    summary.add("career: " + goals.size() + " goals, " + skills.size() + " skills, " + applications.size() + " applications");
                }
                case "projects" -> {
                    List<com.lifora.api.career.CareerProject> projects = careerProjectRepository.findByUserId(userId);
                    sb.append("#### Projects\n");
                    if (projects.isEmpty()) sb.append("- UNKNOWN: no project records stored\n");
                    projects.stream().limit(8).forEach(p -> sb.append("- ").append(p.getName()).append(" · ").append(orUnknown(p.getStatus()))
                            .append(" · ").append(p.getProgress() == null ? "UNKNOWN" : p.getProgress() + "%").append("\n"));
                    summary.add("projects: " + projects.size() + " stored");
                }
                case "finance" -> {
                    List<SavingsGoal> savings = savingsRepository.findByUserId(userId);
                    List<Budget> budgets = budgetRepository.findByUserId(userId);
                    long transactions = transactionRepository.findByUserId(userId).size();
                    sb.append("#### Financial Goals\n");
                    sb.append("- Savings goals: ").append(savings.size()).append("\n");
                    savings.stream().limit(6).forEach(g -> sb.append("  - ").append(g.getName()).append(": ").append(num(g.getCurrentAmount()))
                            .append(" / ").append(num(g.getTargetAmount())).append("\n"));
                    sb.append("- Monthly budgets: ").append(budgets.size()).append(" · transactions: ").append(transactions).append("\n");
                    if (savings.isEmpty() && budgets.isEmpty() && transactions == 0) sb.append("- UNKNOWN: no financial records stored\n");
                    summary.add("finance: " + savings.size() + " savings goals, " + budgets.size() + " budgets, " + transactions + " transactions");
                }
                case "health" -> {
                    try {
                        HealthOverview h = healthOverviewController.overview(null, new com.lifora.api.security.AuthUser(userId, "", "USER", false));
                        sb.append("#### Health\n");
                        sb.append("- Workouts today: ").append(h.workoutsCompleted()).append(" (").append(h.workoutMinutes()).append(" min)\n");
                        sb.append("- Water: ").append(h.waterMl()).append(" / ").append(h.waterGoalMl()).append(" ml · sleep: ")
                                .append(h.sleepMinutes() == null ? "UNKNOWN" : h.sleepMinutes() + " min").append("\n");
                        summary.add("health: " + h.workoutsCompleted() + " workouts, " + h.waterMl() + " ml water today");
                    } catch (Exception e) {
                        sb.append("#### Health\n- UNKNOWN: health overview unavailable\n");
                        summary.add("health: UNKNOWN");
                    }
                }
                case "goals" -> {
                    List<Goal> goals = goalRepository.findByUserId(userId);
                    sb.append("#### Goals\n");
                    if (goals.isEmpty()) sb.append("- UNKNOWN: no goals stored\n");
                    goals.stream().limit(8).forEach(g -> sb.append("- #").append(g.getId()).append(" ").append(escape(g.getTitle()))
                            .append(" · ").append(normalizeGoalStatus(g.getStatus())).append(" · ").append(num(g.getCurrentValue()))
                            .append("/").append(num(g.getTargetValue())).append(" ").append(orUnknown(g.getUnit())).append("\n"));
                    summary.add("goals: " + goals.size() + " stored");
                }
                case "habits" -> {
                    List<HabitOverview> habits = habitService.overview(userId, null, null);
                    List<TodayItem> items = routineService.today(userId, today);
                    long habitsDone = habits.stream().filter(HabitOverview::todayCompleted).count();
                    long routineDone = items.stream().filter(i -> "DONE".equalsIgnoreCase(i.status()) || "COMPLETED".equalsIgnoreCase(i.status())).count();
                    sb.append("#### Habits & Routines\n");
                    sb.append("- Habits: ").append(habits.size()).append(" · completed today: ").append(habitsDone).append("\n");
                    sb.append("- Routine items: ").append(items.size()).append(" · completed: ").append(routineDone).append("\n");
                    if (habits.isEmpty() && items.isEmpty()) sb.append("- UNKNOWN: no habit or routine records stored\n");
                    summary.add("habits: " + habitsDone + "/" + habits.size() + " done; routine: " + routineDone + "/" + items.size());
                }
                case "personal" -> {
                    PersonalProfile profile = profileRepository.findByUserId(userId).stream().findFirst().orElse(null);
                    sb.append("#### Personal\n");
                    if (profile == null) {
                        sb.append("- UNKNOWN: no personal profile stored\n");
                    } else {
                        sb.append("- Preferred name: ").append(orUnknown(profile.getPreferredName()))
                                .append(" · Location: ").append(join(profile.getCity(), profile.getCountry()))
                                .append(" · Institution: ").append(orUnknown(profile.getInstitution())).append("\n");
                    }
                    summary.add("personal: " + (profile == null ? "UNKNOWN" : "profile reviewed"));
                }
                default -> { }
            }
            sb.append("\n");
        }

        sb.append("#### Combined Summary\n");
        for (String line : summary) sb.append("- ").append(line).append("\n");
        sb.append("\n_Domains without stored data are reported as UNKNOWN; nothing is inferred._");
        return sb.toString();
    }

    private String shorten(String text, int max) {
        String value = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        return value.length() > max ? value.substring(0, max - 1) + "…" : value;
    }

    private String stamp(Instant instant) {
        return instant == null ? "UNKNOWN timestamp" : instant.toString();
    }

    private String orUnknown(String value) {
        return value == null || value.isBlank() ? "UNKNOWN" : value;
    }

    private String join(String first, String second) {
        List<String> parts = new ArrayList<>();
        if (first != null && !first.isBlank()) parts.add(first);
        if (second != null && !second.isBlank()) parts.add(second);
        return parts.isEmpty() ? "UNKNOWN" : String.join(", ", parts);
    }

    private String firstNonNull(String first, String second) {
        return first != null ? first : second;
    }

    private String escape(String value) {
        return value == null ? "" : value.replace("|", "\\|").replace("\n", " ");
    }
}
