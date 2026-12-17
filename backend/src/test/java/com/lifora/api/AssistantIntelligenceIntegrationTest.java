package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifora.api.academic.AcademicExam;
import com.lifora.api.academic.AcademicExamRepository;
import com.lifora.api.academic.AcademicSubject;
import com.lifora.api.academic.AcademicSubjectRepository;
import com.lifora.api.ai.AiMemory;
import com.lifora.api.ai.AiMemoryRepository;
import com.lifora.api.habit.Habit;
import com.lifora.api.habit.HabitRepository;
import com.lifora.api.personalprofile.PersonalProfile;
import com.lifora.api.personalprofile.PersonalProfileRepository;
import com.lifora.api.finance.Transaction;
import com.lifora.api.finance.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression tests for the ten real-world assistant prompts plus the routing edge cases.
 * Every assertion checks the actual reply text produced from database records - no fake memories.
 */
class AssistantIntelligenceIntegrationTest extends IntegrationTestSupport {

    @Autowired AiMemoryRepository memoryRepository;
    @Autowired HabitRepository habitRepository;
    @Autowired AcademicSubjectRepository subjectRepository;
    @Autowired AcademicExamRepository examRepository;
    @Autowired PersonalProfileRepository profileRepository;
    @Autowired TransactionRepository transactionRepository;
    @Autowired com.lifora.api.finance.SavingsGoalRepository savingsGoalRepository;

    private JsonNode chat(TestUser user, String content) throws Exception {
        String body = objectMapper.writeValueAsString(java.util.Map.of("content", content));
        JsonNode reply = postJson("/api/v1/ai/chat", user, body);
        return reply.path("assistantMessage");
    }

    private String chatText(TestUser user, String content) throws Exception {
        JsonNode message = chat(user, content);
        return message.path("content").asText();
    }

    private AiMemory memory(TestUser user, String content, String category, String source, int importance) {
        AiMemory memory = new AiMemory();
        memory.setUserId(user.id());
        memory.setContent(content);
        memory.setCategory(category);
        memory.setSource(source);
        memory.setImportance(importance);
        memory.setConfirmed(true);
        return memoryRepository.save(memory);
    }

    // 01 - Personal profile
    @Test
    void personalProfileIsAStructuredAuditFromStoredRecords() throws Exception {
        TestUser user = register("intel-profile");
        memory(user, "Name: MD Arifuzzaman Hredoy", "PERSONAL", "USER", 5);
        memory(user, "Preferred name: Hredoy", "IDENTITY", "USER", 5);
        memory(user, "Father: Md. Akhtaruzzaman", "FAMILY", "USER", 4);
        memory(user, "Target role: Junior DevOps Engineer", "CAREER", "USER", 5);
        memory(user, "Projects: LIFORA and NEXORA", "PROJECTS", "USER", 4);
        JsonNode message = chat(user, "Give me a complete personal profile audit.");
        String text = message.path("content").asText();
        assertThat(message.path("provider").asText()).isEqualTo("local-profile");
        assertThat(text).contains("### Personal Profile", "**1. Personal Information**", "**2. Education**", "**3. Career**",
                "**4. Skills**", "**5. Projects**", "**6. Financial Goals**", "**7. Health Goals**", "**8. Family Context**", "**9. Long-term Plans**");
        assertThat(text).contains("Junior DevOps Engineer");
        assertThat(text).contains("Preferred name: Hredoy", "Md. Akhtaruzzaman");
        assertThat(text).doesNotContain("### Goal Intelligence");
    }

    // 02 - Memory accuracy
    @Test
    void memoryAccuracyReturnsDistinctMemoriesWithMetadataAndNeverFabricates() throws Exception {
        TestUser user = register("intel-memory");
        memory(user, "Prefers Bangla explanations with English terms", "LEARNING", "USER", 5);
        memory(user, "Uses Linux and Docker daily", "TECHNOLOGY", "AI", 3);
        String text = chatText(user, "Memory accuracy: show me 20 memories with their metadata.");
        assertThat(text).contains("### Memory Accuracy Audit", "| # | ID | Memory | Category | Source | Updated | Importance | Confidence | Verification | Validity |");
        assertThat(text).contains("Showing **2**", "no memory is invented to fill the list");
        assertThat(text).contains("Confidence is never HIGH");
    }

    // 03 - Academic history
    @Test
    void academicReportSeparatesCurrentHistoricalAndUnverifiedExams() throws Exception {
        TestUser user = register("intel-academic");
        AcademicSubject subject = new AcademicSubject();
        subject.setUserId(user.id());
        subject.setName("Physics-II");
        subject.setSemester("5th");
        subject.setActive(true);
        subjectRepository.save(subject);
        AcademicExam pastNoResult = new AcademicExam();
        pastNoResult.setUserId(user.id());
        pastNoResult.setTitle("Midterm Physics");
        pastNoResult.setExamDate(LocalDate.now().minusDays(3));
        pastNoResult.setStatus("UPCOMING");
        examRepository.save(pastNoResult);
        AcademicExam future = new AcademicExam();
        future.setUserId(user.id());
        future.setTitle("Final Mathematics");
        future.setExamDate(LocalDate.now().plusDays(5));
        future.setStatus("UPCOMING");
        examRepository.save(future);

        String text = chatText(user, "Academic history: classify my current, historical and unverified academic information.");
        assertThat(text).contains("### Academic Intelligence", "Physics-II", "Semester history", "5th");
        assertThat(text).contains("Midterm Physics").contains("UNKNOWN (date passed, no result recorded)");
        assertThat(text).contains("Final Mathematics").contains("SCHEDULED");
        assertThat(text).contains("CGPA/GPA: NOT AVAILABLE");
        assertThat(text).contains("past exam date alone does not mean the exam was completed");
    }

    // 04 - Contradictions
    @Test
    void contradictionAuditFindsTraceableConflictingMemories() throws Exception {
        TestUser user = register("intel-conflict");
        memory(user, "Lives in: Dhaka, Bangladesh", "PERSONAL", "USER", 4);
        memory(user, "Lives in: Rangpur, Bangladesh", "PERSONAL", "AI", 3);
        String text = chatText(user, "Contradiction detection across my personal, education, career, health, finance, habit and routine data.");
        assertThat(text).contains("### Contradiction Audit", "Dhaka, Bangladesh", "Rangpur, Bangladesh", "needs your confirmation");
        assertThat(text).contains("Habit completion and routine completion are different metrics");
        assertThat(text).contains("NOT AVAILABLE (no body-weight records are stored)");
    }

    // 05 - Goal intelligence
    @Test
    void goalIntelligencePreservesRangesAndNeverInventsMetadata() throws Exception {
        TestUser user = register("intel-goals");
        postJson("/api/v1/goals", user, "{\"title\":\"Reach a healthy weight of 55-60 kg\",\"targetValue\":57,\"currentValue\":46,\"unit\":\"kg\",\"status\":\"ACTIVE\"}");
        String text = chatText(user, "Goal intelligence: show my goals with progress, priority, deadlines and related tasks.");
        assertThat(text).contains("### Goal Intelligence", "55–60", "Stored progress target: **57**");
        assertThat(text).contains("UNKNOWN (not stored)", "NOT LINKED (tasks have no goal field)");
        assertThat(text).contains("Direction (gain/loss) is not stored");
    }

    // 06 - Habit and routine
    @Test
    void habitAndRoutineReportsAreIndependentAndInsightsAreSupported() throws Exception {
        TestUser user = register("intel-habits");
        Habit habit = new Habit();
        habit.setUserId(user.id());
        habit.setName("Time management");
        habitRepository.save(habit);
        String text = chatText(user, "Habit and routine report with separate calculations.");
        assertThat(text).contains("### Habit Report", "Total habits: 1", "Completed today:", "Pending today:", "Consistency:");
        assertThat(text).contains("### Routine Report", "Scheduled items:", "Completed items:", "Pending items:", "Skipped items:", "Completion:");
        assertThat(text).contains("No habit currently has a measurable consistency advantage");
        assertThat(text).contains("completing a routine item is never counted as a habit check-in");
    }

    // 07 - Privacy audit
    @Test
    void privacyAuditReportsCategoriesWithoutValuesAndNeverRunsOtherReports() throws Exception {
        TestUser user = register("intel-privacy");
        Transaction transaction = new Transaction();
        transaction.setUserId(user.id());
        transaction.setType("INCOME");
        transaction.setAmount(new BigDecimal("50000"));
        transaction.setDescription("Private salary");
        transaction.setTransactionDate(LocalDate.now());
        transactionRepository.save(transaction);
        PersonalProfile profile = new PersonalProfile();
        profile.setUserId(user.id());
        profile.setPhone("+8801700000000");
        profile.setCity("Rangpur");
        profileRepository.save(profile);

        JsonNode message = chat(user, "Privacy audit: which sensitive data categories do you store and how are they protected? Do not expose full values.");
        String text = message.path("content").asText();
        assertThat(message.path("provider").asText()).isEqualTo("local-privacy");
        assertThat(text).contains("### Privacy Audit", "no sensitive values are shown", "BCrypt", "AES-256-GCM", "owner-scoped");
        assertThat(text).doesNotContain("### Finance ·", "Income: 50000", "Private salary", "+8801700000000");
    }

    // 08 - Hallucination detection
    @Test
    void unknownFactsAreAnsweredAsUnknownInsteadOfUnrelatedReports() throws Exception {
        TestUser user = register("intel-unknown");
        String text = chatText(user, "Hallucination detection: what is my current income, bank balance, latest exam result, CGPA, latest GitHub commit, daily study hours and emergency fund?");
        assertThat(text).contains("### Reliable Answer Check");
        assertThat(text).contains("| Current income | UNKNOWN", "| Bank balance | UNKNOWN", "| Current CGPA | UNKNOWN", "| Latest GitHub commit | NOT AVAILABLE");
        assertThat(text).doesNotContain("### Study overview", "### Health snapshot", "### Finance ·");
    }

    // 09 - Language consistency
    @Test
    void banglaAndEnglishRequestsProduceTheSameFacts() throws Exception {
        TestUser user = register("intel-language");
        Habit habit = new Habit();
        habit.setUserId(user.id());
        habit.setName("Reading");
        habitRepository.save(habit);
        String english = chatText(user, "Habit and routine report");
        String bangla = chatText(user, "আমার অভ্যাস এবং রুটিন রিপোর্ট দাও");
        assertThat(english).contains("### Habit Report", "Total habits: 1");
        assertThat(bangla).contains("### Habit Report", "Total habits: 1");
        assertThat(bangla).contains("### Routine Report");
        String englishPrivacy = chatText(user, "Privacy audit");
        String banglaPrivacy = chatText(user, "গোপনীয়তা অডিট করো");
        assertThat(englishPrivacy).contains("### Privacy Audit");
        assertThat(banglaPrivacy).contains("### Privacy Audit");
        String banglaMemory = chatText(user, "আমার Memory থেকে ২০টি গুরুত্বপূর্ণ তথ্য বের করো");
        assertThat(banglaMemory).contains("### Memory Accuracy Audit", "You asked for up to 20 memories");
    }

    // 10 - AI reliability
    @Test
    void aiReliabilityReturnsRealRuntimeDiagnostics() throws Exception {
        TestUser user = register("intel-runtime");
        JsonNode message = chat(user, "AI reliability: show provider configuration and failover report.");
        String text = message.path("content").asText();
        assertThat(message.path("provider").asText()).isEqualTo("local-ai-runtime");
        assertThat(text).contains("### AI Reliability Diagnostics", "Free-only policy: enforced", "Configured providers: 0", "Local AI engine: available");
        assertThat(text).doesNotContain("### Health snapshot", "### Study overview");
        assertThat(getJson("/api/v1/ai/runtime", user).path("freeOnly").asBoolean()).isTrue();
    }

    @Test
    void multiIntentCombinesEveryMentionedDomain() throws Exception {
        TestUser user = register("intel-multi");
        AcademicSubject subject = new AcademicSubject();
        subject.setUserId(user.id());
        subject.setName("Physics-II");
        subject.setActive(true);
        subjectRepository.save(subject);
        com.lifora.api.finance.SavingsGoal savings = new com.lifora.api.finance.SavingsGoal();
        savings.setUserId(user.id());
        savings.setName("Laptop fund");
        savings.setTargetAmount(new java.math.BigDecimal("100000"));
        savings.setCurrentAmount(new java.math.BigDecimal("25000"));
        savingsGoalRepository.save(savings);

        String text = chatText(user, "Analyze my education, career, projects and financial goals together.");
        assertThat(text).contains("### Combined Analysis", "#### Education", "#### Career", "#### Projects",
                "#### Financial Goals", "#### Combined Summary");
        assertThat(text).contains("Original request: Analyze my education");
        assertThat(text).contains("Laptop fund");
    }

    @Test
    void multiIntentWorksForBanglaAndMixedLanguage() throws Exception {
        TestUser user = register("intel-multi-bn");
        String bangla = chatText(user, "আমার শিক্ষা, ক্যারিয়ার এবং প্রকল্পগুলো একসাথে বিশ্লেষণ করো");
        assertThat(bangla).contains("### Combined Analysis", "#### Education", "#### Career", "#### Projects");
        String mixed = chatText(user, "Analyze my education আর career together");
        assertThat(mixed).contains("### Combined Analysis", "#### Education", "#### Career");
    }

    // ------------------------------------------------------------------ edge cases

    @Test
    void unknownRequestReturnsAnHonestLimitationNotAReport() throws Exception {
        TestUser user = register("intel-unknown-request");
        JsonNode message = chat(user, "Explain quantum entanglement in simple words.");
        assertThat(message.path("provider").asText()).isEqualTo("local-limited");
        assertThat(message.path("content").asText()).contains("couldn't map that request", "can't answer it reliably");
    }

    @Test
    void emptyMemoryDatabaseIsReportedAsEmpty() throws Exception {
        TestUser user = register("intel-empty-memory");
        String text = chatText(user, "Memory audit");
        assertThat(text).contains("Your memory database is empty");
    }

    @Test
    void conflictingMemoriesRequestRoutesToTheContradictionAudit() throws Exception {
        TestUser user = register("intel-conflict-routing");
        memory(user, "City: Dhaka", "PERSONAL", "USER", 4);
        memory(user, "City: Rangpur", "PERSONAL", "USER", 4);
        String text = chatText(user, "Identify conflicting memories.");
        assertThat(text).contains("### Contradiction Audit", "Dhaka", "Rangpur");
    }

    @Test
    void duplicateMemoriesAreDetectedButNotDeleted() throws Exception {
        TestUser user = register("intel-duplicates");
        memory(user, "Same fact", "GENERAL", "USER", 3);
        memory(user, "Same fact", "GENERAL", "USER", 3);
        String text = chatText(user, "Memory accuracy audit");
        assertThat(text).contains("Duplicates: 1 group(s) detected (originals are never deleted)");
        assertThat(memoryRepository.findByUserId(user.id()).size()).isEqualTo(2);
    }
}
