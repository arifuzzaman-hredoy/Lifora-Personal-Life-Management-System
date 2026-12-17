package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifora.api.academic.AcademicExamRepository;
import com.lifora.api.academic.AcademicSubjectRepository;
import com.lifora.api.calendar.CalendarEventRepository;
import com.lifora.api.finance.TransactionRepository;
import com.lifora.api.goal.GoalRepository;
import com.lifora.api.habit.HabitLogRepository;
import com.lifora.api.habit.HabitRepository;
import com.lifora.api.health.SleepRecordRepository;
import com.lifora.api.health.WaterLogRepository;
import com.lifora.api.personal.JournalEntryRepository;
import com.lifora.api.routine.ActivityRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AiToolModulesIntegrationTest extends IntegrationTestSupport {
    @Autowired HabitRepository habitRepository;
    @Autowired HabitLogRepository habitLogRepository;
    @Autowired GoalRepository goalRepository;
    @Autowired ActivityRepository activityRepository;
    @Autowired AcademicSubjectRepository subjectRepository;
    @Autowired AcademicExamRepository examRepository;
    @Autowired TransactionRepository transactionRepository;
    @Autowired JournalEntryRepository journalRepository;
    @Autowired CalendarEventRepository eventRepository;
    @Autowired WaterLogRepository waterRepository;
    @Autowired SleepRecordRepository sleepRepository;

    private String chat(TestUser user, String content) throws Exception {
        JsonNode reply = postJson("/api/v1/ai/chat", user, objectMapper.writeValueAsString(java.util.Map.of("content", content)));
        return reply.path("assistantMessage").path("content").asText();
    }

    private JsonNode pendingAction(TestUser user, String summaryFragment) throws Exception {
        for (JsonNode action : getJson("/api/v1/ai/actions?status=PENDING", user)) {
            if (action.path("summary").asText().contains(summaryFragment)) return action;
        }
        throw new AssertionError("No pending action containing " + summaryFragment);
    }

    @Test
    void habitsCanBeAddedListedCompletedAndDeletedWithConfirmation() throws Exception {
        TestUser user = register("ai-habits");
        assertThat(chat(user, "add habit Drink 3L water")).contains("Habit #").contains("created");
        long habitId = habitRepository.findByUserId(user.id()).get(0).getId();
        assertThat(chat(user, "show my habits")).contains("Drink 3L water");
        assertThat(chat(user, "complete habit " + habitId)).contains("checked in").contains("streak");
        assertThat(habitLogRepository.findByHabitIdAndLogDate(habitId, java.time.LocalDate.now(java.time.ZoneId.of("Asia/Dhaka")))).isPresent();
        // Second completion does not untick the habit.
        assertThat(chat(user, "complete habit " + habitId)).contains("already completed");

        assertThat(chat(user, "delete habit " + habitId)).contains("needs your confirmation");
        long actionId = pendingAction(user, "Delete habit #" + habitId).path("id").asLong();
        assertThat(habitRepository.findById(habitId)).isPresent();
        postJson("/api/v1/ai/actions/" + actionId + "/confirm", user, "");
        assertThat(habitRepository.findById(habitId)).isEmpty();
    }

    @Test
    void goalsCanBeAddedUpdatedAndDeletedWithConfirmation() throws Exception {
        TestUser user = register("ai-goals");
        assertThat(chat(user, "add goal Read 12 books")).contains("Goal #").contains("created");
        long goalId = goalRepository.findByUserId(user.id()).get(0).getId();
        assertThat(chat(user, "update goal " + goalId + " progress 40")).contains("40").contains("100");
        assertThat(goalRepository.findById(goalId).orElseThrow().getCurrentValue()).isEqualByComparingTo("40");
        assertThat(chat(user, "show my goals")).contains("Read 12 books").contains("[ACTIVE]");
        assertThat(chat(user, "update goal " + goalId + " progress 100")).contains("completed");
        assertThat(goalRepository.findById(goalId).orElseThrow().getStatus()).isEqualTo("COMPLETED");

        assertThat(chat(user, "update goal " + goalId + " progress -5")).contains("couldn't do that");
        chat(user, "delete goal " + goalId);
        long actionId = pendingAction(user, "Delete goal #" + goalId).path("id").asLong();
        postJson("/api/v1/ai/actions/" + actionId + "/cancel", user, "");
        assertThat(goalRepository.findById(goalId)).isPresent();
    }

    @Test
    void routineActivitiesCanBeScheduledListedAndDeletedWithConfirmation() throws Exception {
        TestUser user = register("ai-routine");
        assertThat(chat(user, "add activity Evening study at 19:30")).contains("Activity #").contains("19:30");
        assertThat(activityRepository.findByUserId(user.id())).hasSize(1);
        long activityId = activityRepository.findByUserId(user.id()).get(0).getId();
        assertThat(chat(user, "list routine")).contains("Evening study");
        assertThat(chat(user, "add activity Bad time at 25:00")).contains("couldn't do that");
        assertThat(chat(user, "delete activity " + activityId)).contains("needs your confirmation");
        long actionId = pendingAction(user, "Delete activity #" + activityId).path("id").asLong();
        postJson("/api/v1/ai/actions/" + actionId + "/confirm", user, "");
        assertThat(activityRepository.findById(activityId)).isEmpty();
    }

    @Test
    void academicsSubjectsAndExamsAreSupported() throws Exception {
        TestUser user = register("ai-academics");
        assertThat(chat(user, "add subject Database Management")).contains("Subject #");
        assertThat(subjectRepository.findByUserId(user.id())).hasSize(1);
        assertThat(chat(user, "show my subjects")).contains("Database Management");
        assertThat(chat(user, "add exam DBMS Final on 2026-12-30")).contains("Exam #").contains("2026-12-30");
        assertThat(examRepository.findByUserId(user.id())).hasSize(1);
        long examId = examRepository.findByUserId(user.id()).get(0).getId();
        assertThat(chat(user, "list exams")).contains("DBMS Final");
        assertThat(chat(user, "add exam Bad date on 2026-13-40")).contains("couldn't do that");

        chat(user, "delete exam " + examId);
        long actionId = pendingAction(user, "Delete exam #" + examId).path("id").asLong();
        postJson("/api/v1/ai/actions/" + actionId + "/confirm", user, "");
        assertThat(examRepository.findById(examId)).isEmpty();
    }

    @Test
    void financialChangesRequireConfirmationBeforeExecuting() throws Exception {
        TestUser user = register("ai-finance");
        assertThat(chat(user, "add expense 250 Lunch with friends")).contains("needs your confirmation").contains("Add expense");
        assertThat(transactionRepository.findByUserId(user.id())).isEmpty();
        long expenseAction = pendingAction(user, "Add expense").path("id").asLong();
        assertThat(pendingAction(user, "Add expense").path("actionType").asText()).isEqualTo("ADD_EXPENSE");
        JsonNode confirmed = postJson("/api/v1/ai/actions/" + expenseAction + "/confirm", user, "");
        assertThat(confirmed.path("status").asText()).isEqualTo("CONFIRMED");
        assertThat(transactionRepository.findByUserId(user.id())).hasSize(1);
        var tx = transactionRepository.findByUserId(user.id()).get(0);
        assertThat(tx.getType()).isEqualTo("EXPENSE");
        assertThat(tx.getAmount()).isEqualByComparingTo("250.00");
        assertThat(tx.getDescription()).isEqualTo("Lunch with friends");

        // Income is staged as well.
        chat(user, "add income 5000 Allowance");
        long incomeAction = pendingAction(user, "Add income").path("id").asLong();
        assertThat(transactionRepository.findByUserId(user.id())).hasSize(1);
        postJson("/api/v1/ai/actions/" + incomeAction + "/confirm", user, "");
        assertThat(transactionRepository.findByUserId(user.id())).hasSize(2);

        assertThat(chat(user, "show my transactions")).contains("Lunch with friends").contains("Allowance");
        assertThat(chat(user, "add expense 0 Free money")).contains("couldn't do that");
        assertThat(chat(user, "add expense 10.999 Too precise")).contains("couldn't do that");

        chat(user, "delete transaction " + tx.getId());
        long deleteAction = pendingAction(user, "Delete transaction #" + tx.getId()).path("id").asLong();
        postJson("/api/v1/ai/actions/" + deleteAction + "/confirm", user, "");
        assertThat(transactionRepository.findById(tx.getId())).isEmpty();

        // Replay of a confirmed financial action is rejected.
        mockMvc.perform(web(post("/api/v1/ai/actions/" + expenseAction + "/confirm"), user)).andExpect(status().isBadRequest());
    }

    @Test
    void healthNotesAndCalendarToolsWork() throws Exception {
        TestUser user = register("ai-varied");
        assertThat(chat(user, "log water 250")).contains("250").contains("Today's total: 250");
        assertThat(chat(user, "log water 1500 ml")).contains("Today's total: 1750");
        assertThat(chat(user, "log water 99999")).contains("couldn't do that");
        assertThat(waterRepository.findByUserId(user.id())).hasSize(2);
        assertThat(chat(user, "log sleep 7.5")).contains("450 minutes");
        assertThat(sleepRepository.findByUserId(user.id())).hasSize(1);
        assertThat(chat(user, "show health")).contains("1750 / 2000 ml").contains("450 min");

        assertThat(chat(user, "add note Revised Java collections today")).contains("Note #");
        assertThat(journalRepository.findByUserId(user.id())).hasSize(1);
        long noteId = journalRepository.findByUserId(user.id()).get(0).getId();
        assertThat(chat(user, "list notes")).contains("Revised Java collections today");
        chat(user, "delete note " + noteId);
        long noteAction = pendingAction(user, "Delete note #" + noteId).path("id").asLong();
        postJson("/api/v1/ai/actions/" + noteAction + "/confirm", user, "");
        assertThat(journalRepository.findById(noteId)).isEmpty();

        assertThat(chat(user, "add event Dentist appointment on 2026-12-20 at 16:00")).contains("Event #").contains("16:00");
        assertThat(chat(user, "add event Eid holiday on 2027-03-20")).contains("all day");
        assertThat(eventRepository.findByUserId(user.id())).hasSize(2);
        assertThat(chat(user, "show my events")).contains("Dentist appointment");
        long eventId = eventRepository.findByUserId(user.id()).stream().filter(e -> e.getTitle().startsWith("Dentist")).findFirst().orElseThrow().getId();
        chat(user, "delete event " + eventId);
        long eventAction = pendingAction(user, "Delete event #" + eventId).path("id").asLong();
        postJson("/api/v1/ai/actions/" + eventAction + "/confirm", user, "");
        assertThat(eventRepository.findById(eventId)).isEmpty();
    }

    @Test
    void toolsAreOwnerScopedAndInvalidInputsAreRejected() throws Exception {
        TestUser owner = register("ai-owner");
        TestUser other = register("ai-other");
        chat(owner, "add event Owner event on 2026-12-25");
        long eventId = eventRepository.findByUserId(owner.id()).get(0).getId();
        long noteId = 999999L;
        // Another user cannot delete or see the owner's event.
        String reply = chat(other, "delete event " + eventId);
        assertThat(reply).contains("couldn't do that").contains("not found");
        assertThat(chat(other, "show my events")).doesNotContain("Owner event");
        assertThat(getJson("/api/v1/ai/actions?status=PENDING", other).size()).isZero();
        // Validation failures are reported, not executed.
        assertThat(chat(owner, "add habit " + "x".repeat(200))).contains("couldn't do that").contains("at most");
        assertThat(chat(owner, "delete note " + noteId)).contains("couldn't do that");
    }
}
