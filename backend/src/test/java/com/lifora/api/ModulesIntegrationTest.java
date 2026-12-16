package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ModulesIntegrationTest extends IntegrationTestSupport {

    @Test
    void routineAndHabitFlow_withConflictsAndReschedule() throws Exception {
        TestUser user = register("routine");
        String today = getJson("/api/v1/dashboard", user).path("date").asText();

        JsonNode r1 = postJson("/api/v1/routines", user, "{\"name\":\"Weekday routine\",\"description\":\"Test routine\"}");
        String activityJson = "{\"routineId\":" + r1.path("id").asLong() + ",\"title\":\"Deep work\",\"daysOfWeek\":\"1,2,3,4,5,6,7\",\"startTime\":\"09:00:00\",\"endTime\":\"10:30:00\",\"category\":\"WORK\"}";
        JsonNode a1 = postJson("/api/v1/activities", user, activityJson);
        assertThat(a1.path("title").asText()).isEqualTo("Deep work");

        // Invalid end time is rejected
        mockMvc.perform(web(post("/api/v1/activities"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Bad\",\"startTime\":\"11:00:00\",\"endTime\":\"10:00:00\"}"))
                .andExpect(status().isBadRequest());

        // Overlapping activity -> conflict + reschedule suggestion
        JsonNode overlap = postJson("/api/v1/activities", user, "{\"title\":\"Overlapping meeting\",\"daysOfWeek\":\"1,2,3,4,5,6,7\",\"startTime\":\"10:00:00\",\"endTime\":\"11:00:00\",\"category\":\"MEETING\"}");
        JsonNode conflicts = getJson("/api/v1/routines/conflicts?date=" + today, user);
        assertThat(conflicts.size()).isGreaterThanOrEqualTo(1);
        JsonNode suggestion = getJson("/api/v1/routines/suggest-reschedule?activityId=" + overlap.path("id").asLong() + "&date=" + today, user);
        assertThat(suggestion.path("found").asBoolean()).isTrue();

        // Log activity completed & view today
        JsonNode log = postJson("/api/v1/activities/" + a1.path("id").asLong() + "/log", user, "{\"date\":\"" + today + "\",\"status\":\"COMPLETED\"}");
        assertThat(log.path("status").asText()).isEqualTo("COMPLETED");
        JsonNode todayList = getJson("/api/v1/routines/today?date=" + today, user);
        boolean foundCompleted = false;
        for (JsonNode item : todayList) if (item.path("activity").path("id").asLong() == a1.path("id").asLong() && "COMPLETED".equals(item.path("status").asText())) foundCompleted = true;
        assertThat(foundCompleted).isTrue();

        // Clear the log
        mockMvc.perform(web(post("/api/v1/activities/" + a1.path("id").asLong() + "/log"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"" + today + "\",\"status\":\"CLEAR\"}"))
                .andExpect(status().isNoContent());

        // Habits
        JsonNode habit = postJson("/api/v1/habits", user, "{\"name\":\"Read 20 minutes\",\"category\":\"LEARNING\",\"frequency\":\"DAILY\",\"targetPerPeriod\":1}");
        long habitId = habit.path("id").asLong();
        JsonNode toggle = postJson("/api/v1/habits/" + habitId + "/toggle?date=" + today, user, "");
        assertThat(toggle.path("completed").asBoolean()).isTrue();
        assertThat(toggle.path("currentStreak").asInt()).isEqualTo(1);
        JsonNode overview = getJson("/api/v1/habits/overview", user);
        assertThat(overview.get(0).path("todayCompleted").asBoolean()).isTrue();
        assertThat(overview.get(0).path("currentStreak").asInt()).isEqualTo(1);
        // Toggle again -> uncompleted
        JsonNode untoggle = postJson("/api/v1/habits/" + habitId + "/toggle?date=" + today, user, "");
        assertThat(untoggle.path("completed").asBoolean()).isFalse();
        // Future date rejected
        mockMvc.perform(web(post("/api/v1/habits/" + habitId + "/toggle?date=" + LocalDate.parse(today).plusDays(1)), user))
                .andExpect(status().isBadRequest());
    }

    @Test
    void taskWorkflow_subtasksDependenciesRecurrenceAndIsolation() throws Exception {
        TestUser user = register("tasks");
        String today = getJson("/api/v1/dashboard", user).path("date").asText();

        JsonNode parent = postJson("/api/v1/tasks", user, "{\"title\":\"Submit lab report\",\"priority\":\"HIGH\",\"dueDate\":\"" + today + "\",\"dueTime\":\"18:00:00\",\"category\":\"Study\",\"reminderMinutes\":30}");
        long parentId = parent.path("id").asLong();
        JsonNode subtask = postJson("/api/v1/tasks", user, "{\"title\":\"Write method section\",\"parentTaskId\":" + parentId + "}");
        JsonNode other = postJson("/api/v1/tasks", user, "{\"title\":\"Other task\"}");
        JsonNode recurring = postJson("/api/v1/tasks", user, "{\"title\":\"Daily review\",\"recurrence\":\"DAILY\",\"dueDate\":\"" + today + "\"}");

        JsonNode subtasks = getJson("/api/v1/tasks/" + parentId + "/subtasks", user);
        assertThat(subtasks.size()).isEqualTo(1);
        assertThat(subtasks.get(0).path("title").asText()).isEqualTo("Write method section");

        // Dependencies + cycle prevention
        JsonNode dep = postJson("/api/v1/tasks/" + parentId + "/dependencies", user, "{\"dependsOnTaskId\":" + other.path("id").asLong() + "}");
        assertThat(dep.path("dependsOnTitle").asText()).isEqualTo("Other task");
        mockMvc.perform(web(post("/api/v1/tasks/" + other.path("id").asLong() + "/dependencies"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dependsOnTaskId\":" + parentId + "}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(web(post("/api/v1/tasks/" + parentId + "/dependencies"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dependsOnTaskId\":" + parentId + "}"))
                .andExpect(status().isBadRequest());

        // Complete recurring task -> next occurrence
        JsonNode complete = postJson("/api/v1/tasks/" + recurring.path("id").asLong() + "/complete", user, "");
        assertThat(complete.path("task").path("status").asText()).isEqualTo("DONE");
        assertThat(complete.path("nextOccurrence").path("dueDate").asText()).isEqualTo(LocalDate.parse(today).plusDays(1).toString());
        assertThat(complete.path("nextOccurrence").path("status").asText()).isEqualTo("TODO");

        // Reopen
        JsonNode reopened = postJson("/api/v1/tasks/" + recurring.path("id").asLong() + "/reopen", user, "");
        assertThat(reopened.path("status").asText()).isEqualTo("TODO");

        JsonNode summary = getJson("/api/v1/tasks/summary", user);
        assertThat(summary.path("total").asInt()).isGreaterThanOrEqualTo(5);
        assertThat(summary.path("open").isMissingNode()).isTrue();
        assertThat(summary.path("todo").asInt()).isGreaterThanOrEqualTo(1);

        // Cross-user isolation
        TestUser intruder = register("intruder");
        mockMvc.perform(get("/api/v1/tasks/" + parentId).cookie(intruder.cookie())).andExpect(status().isNotFound());
        mockMvc.perform(web(delete("/api/v1/tasks/" + parentId), intruder)).andExpect(status().isNotFound());
        mockMvc.perform(web(put("/api/v1/tasks/" + parentId), intruder).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Hacked\"}"))
                .andExpect(status().isNotFound());
        JsonNode intruderTasks = getJson("/api/v1/tasks", intruder);
        assertThat(intruderTasks.size()).isZero();
    }

    @Test
    void financeHealthCareAcademicsCalendarDashboardReportsSearch() throws Exception {
        TestUser user = register("modules");
        JsonNode dash = getJson("/api/v1/dashboard", user);
        String today = dash.path("date").asText();
        String month = getJson("/api/v1/finance/summary", user).path("month").asText();

        // ---- Finance: seeded categories ----
        JsonNode categories = getJson("/api/v1/finance/categories", user);
        assertThat(categories.size()).isGreaterThanOrEqualTo(13);
        long foodCategoryId = -1;
        for (JsonNode c : categories) if ("EXPENSE".equals(c.path("type").asText()) && c.path("name").asText().contains("Food")) foodCategoryId = c.path("id").asLong();
        assertThat(foodCategoryId).isPositive();
        postJson("/api/v1/transactions", user, "{\"type\":\"INCOME\",\"amount\":50000,\"description\":\"Monthly salary\",\"transactionDate\":\"" + today + "\"}");
        postJson("/api/v1/transactions", user, "{\"type\":\"EXPENSE\",\"amount\":1200.50,\"categoryId\":" + foodCategoryId + ",\"description\":\"Groceries\",\"transactionDate\":\"" + today + "\"}");
        postJson("/api/v1/budgets", user, "{\"categoryId\":" + foodCategoryId + ",\"month\":\"" + month + "\",\"limitAmount\":5000}");
        JsonNode savings = postJson("/api/v1/savings-goals", user, "{\"name\":\"Emergency fund\",\"targetAmount\":1000,\"currentAmount\":0}");
        JsonNode afterContribution = postJson("/api/v1/savings-goals/" + savings.path("id").asLong() + "/contribute", user, "{\"amount\":1000}");
        assertThat(afterContribution.path("status").asText()).isEqualTo("COMPLETED");
        assertThat(getJson("/api/v1/savings-goals/" + savings.path("id").asLong() + "/contributions", user).size()).isEqualTo(1);

        JsonNode summary = getJson("/api/v1/finance/summary?month=" + month, user);
        assertThat(summary.path("income").decimalValue()).isEqualByComparingTo("50000");
        assertThat(summary.path("expense").decimalValue()).isEqualByComparingTo("1200.50");
        assertThat(summary.path("budgets").get(0).path("overBudget").asBoolean()).isFalse();
        assertThat(summary.path("topExpenseCategories").get(0).path("categoryName").asText()).isEqualTo("Food & Dining");
        JsonNode report = getJson("/api/v1/finance/report?from=" + LocalDate.parse(today).minusDays(7) + "&to=" + today, user);
        assertThat(report.path("transactionCount").asInt()).isEqualTo(2);

        // ---- Health ----
        JsonNode water = postJson("/api/v1/water", user, "{\"amountMl\":500,\"logDate\":\"" + today + "\"}");
        assertThat(water.path("amountMl").asInt()).isEqualTo(500);
        assertThat(getJson("/api/v1/water/summary?date=" + today, user).path("totalMl").asInt()).isEqualTo(500);
        JsonNode workout = postJson("/api/v1/workouts", user, "{\"title\":\"Morning strength\",\"workoutDate\":\"" + today + "\",\"durationMinutes\":45,\"workoutType\":\"STRENGTH\",\"status\":\"COMPLETED\",\"caloriesBurned\":250,\"exercises\":[{\"exerciseName\":\"Push-up\",\"sets\":3,\"reps\":12},{\"exerciseName\":\"Squat\",\"sets\":3,\"reps\":15}]}");
        assertThat(workout.path("exercises").size()).isEqualTo(2);
        assertThat(getJson("/api/v1/exercises", user).size()).isGreaterThanOrEqualTo(20);
        JsonNode health = getJson("/api/v1/health/overview?date=" + today, user);
        assertThat(health.path("workoutsCompleted").asInt()).isEqualTo(1);
        assertThat(health.path("workoutMinutes").asInt()).isEqualTo(45);
        assertThat(health.path("waterMl").asInt()).isEqualTo(500);
        postJson("/api/v1/meals", user, "{\"mealDate\":\"" + today + "\",\"mealType\":\"LUNCH\",\"description\":\"Rice and fish\",\"calories\":600,\"proteinG\":35}");
        postJson("/api/v1/sleep-records", user, "{\"sleepDate\":\"" + today + "\",\"durationMinutes\":450,\"quality\":4}");
        JsonNode health2 = getJson("/api/v1/health/overview?date=" + today, user);
        assertThat(health2.path("caloriesConsumed").asInt()).isEqualTo(600);
        assertThat(health2.path("sleepMinutes").asInt()).isEqualTo(450);

        // ---- Personal care ----
        JsonNode care = getJson("/api/v1/personal-care/today?date=" + today, user);
        assertThat(care.size()).isGreaterThan(0);
        long careId = care.get(0).path("task").path("id").asLong();
        JsonNode careLogged = postJson("/api/v1/personal-care/" + careId + "/log", user, "{\"date\":\"" + today + "\",\"completed\":true}");
        assertThat(careLogged.path("completed").asBoolean()).isTrue();

        // ---- Academics ----
        JsonNode subject = postJson("/api/v1/subjects", user, "{\"name\":\"Data Structures\",\"code\":\"CSE201\",\"institution\":\"University\",\"semester\":\"Fall 2026\"}");
        long subjectId = subject.path("id").asLong();
        postJson("/api/v1/chapters", user, "{\"subjectId\":" + subjectId + ",\"title\":\"Trees\",\"chapterNumber\":1,\"status\":\"COMPLETED\",\"estimatedHours\":3}");
        postJson("/api/v1/chapters", user, "{\"subjectId\":" + subjectId + ",\"title\":\"Graphs\",\"chapterNumber\":2,\"status\":\"IN_PROGRESS\",\"estimatedHours\":4}");
        postJson("/api/v1/exams", user, "{\"subjectId\":" + subjectId + ",\"title\":\"Midterm\",\"examDate\":\"" + LocalDate.parse(today).plusDays(5) + "\"}");
        postJson("/api/v1/assignments", user, "{\"subjectId\":" + subjectId + ",\"title\":\"Lab 3\",\"dueDate\":\"" + LocalDate.parse(today).plusDays(2) + "\"}");
        postJson("/api/v1/study-sessions", user, "{\"subjectId\":" + subjectId + ",\"title\":\"Trees revision\",\"sessionDate\":\"" + today + "\",\"durationMinutes\":50,\"completed\":true}");
        JsonNode academics = getJson("/api/v1/academics/overview", user);
        assertThat(academics.path("subjects").get(0).path("chaptersTotal").asInt()).isEqualTo(2);
        assertThat(academics.path("subjects").get(0).path("progressPercent").asDouble()).isEqualTo(50.0);
        assertThat(academics.path("upcomingExams").size()).isEqualTo(1);
        assertThat(academics.path("upcomingExams").get(0).path("daysLeft").asInt()).isEqualTo(5);
        assertThat(academics.path("studyMinutes7d").asInt()).isEqualTo(50);

        // ---- Calendar ----
        JsonNode event = postJson("/api/v1/events", user, "{\"title\":\"Dentist appointment\",\"eventType\":\"APPOINTMENT\",\"startAt\":\"" + today + "T15:00:00Z\",\"endAt\":\"" + today + "T16:00:00Z\",\"location\":\"City Clinic\"}");
        assertThat(event.path("title").asText()).isEqualTo("Dentist appointment");
        JsonNode cal = getJson("/api/v1/calendar?from=" + today + "&to=" + LocalDate.parse(today).plusDays(6), user);
        boolean hasEvent = false, hasExam = false, hasTask = false;
        for (JsonNode item : cal) {
            if ("event".equals(item.path("source").asText())) hasEvent = true;
            if ("exam".equals(item.path("source").asText())) hasExam = true;
            if ("assignment".equals(item.path("source").asText())) hasTask = true;
        }
        assertThat(hasEvent && hasExam && hasTask).isTrue();
        mockMvc.perform(get("/api/v1/calendar?from=" + today + "&to=" + LocalDate.parse(today).minusDays(1)).cookie(user.cookie()))
                .andExpect(status().isBadRequest());

        // ---- Dashboard / Reports / Search ----
        JsonNode dash2 = getJson("/api/v1/dashboard", user);
        assertThat(dash2.path("greeting").path("name").asText()).isEqualTo("Test");
        assertThat(dash2.path("summary").path("study").path("studyMinutes").asInt()).isEqualTo(50);
        assertThat(dash2.path("todayRoutine").isArray()).isTrue();
        assertThat(dash2.path("health").path("workoutsCompleted").asInt()).isEqualTo(1);
        assertThat(dash2.path("upcomingSocial").isArray()).isTrue();

        JsonNode daily = getJson("/api/v1/reports/daily", user);
        assertThat(daily.path("period").asText()).isEqualTo("daily");
        assertThat(daily.path("study").path("studyMinutes").asInt()).isEqualTo(50);
        assertThat(daily.path("health").path("workoutsCompleted").asInt()).isEqualTo(1);
        assertThat(daily.path("finance").path("expense").decimalValue()).isEqualByComparingTo("1200.50");
        JsonNode weekly = getJson("/api/v1/reports/weekly", user);
        assertThat(weekly.path("days").asInt()).isEqualTo(7);
        JsonNode monthly = getJson("/api/v1/reports/monthly?month=" + month, user);
        assertThat(monthly.path("period").asText()).isEqualTo("monthly");
        JsonNode overview = getJson("/api/v1/reports/overview", user);
        assertThat(overview.path("daily").path("period").asText()).isEqualTo("daily");

        String searchBody = mockMvc.perform(get("/api/v1/search").param("q", "Data Structures").cookie(user.cookie()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode search = objectMapper.readTree(searchBody);
        assertThat(search.path("total").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(search.toString()).contains("Data Structures");

        // Goals
        JsonNode goal = postJson("/api/v1/goals", user, "{\"title\":\"Read 12 books\",\"targetValue\":12,\"currentValue\":0,\"unit\":\"books\"}");
        JsonNode progress = objectMapper.readTree(mockMvc.perform(web(patch("/api/v1/goals/" + goal.path("id").asLong() + "/progress"), user)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"currentValue\":12}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(progress.path("status").asText()).isEqualTo("COMPLETED");

        // Export + audit + account deletion guard
        String export = mockMvc.perform(get("/api/v1/account/export").cookie(user.cookie())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode exported = objectMapper.readTree(export);
        assertThat(exported.path("application").asText()).isEqualTo("LIFORA");
        assertThat(exported.path("taskRepository").isArray()).isTrue();
        assertThat(exported.path("profile").path("email").asText()).isEqualTo(user.email());
        assertThat(getJson("/api/v1/me/audit", user).size()).isGreaterThanOrEqualTo(1);

        mockMvc.perform(web(delete("/api/v1/account"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Str0ngPass!2026\",\"confirmation\":\"nope\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(web(delete("/api/v1/account"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Str0ngPass!2026\",\"confirmation\":\"DELETE\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/me").cookie(user.cookie())).andExpect(status().isUnauthorized());
    }

    @Test
    void englishCareerWellnessSocialPersonalEndpoints() throws Exception {
        TestUser user = register("extra");
        String today = getJson("/api/v1/dashboard", user).path("date").asText();

        // English & reading
        postJson("/api/v1/vocabulary", user, "{\"word\":\"resilient\",\"meaning\":\"able to recover quickly\",\"masteryLevel\":2,\"reviewDate\":\"" + today + "\"}");
        postJson("/api/v1/practice-sessions", user, "{\"practiceType\":\"SPEAKING\",\"title\":\"Shadowing practice\",\"sessionDate\":\"" + today + "\",\"durationMinutes\":20,\"completed\":true}");
        JsonNode book = postJson("/api/v1/books", user, "{\"title\":\"Atomic Habits\",\"author\":\"James Clear\",\"totalPages\":320,\"status\":\"READING\"}");
        postJson("/api/v1/reading-logs", user, "{\"bookId\":" + book.path("id").asLong() + ",\"logDate\":\"" + today + "\",\"pagesRead\":15,\"minutes\":25}");
        JsonNode english = getJson("/api/v1/english/overview", user);
        assertThat(english.path("vocabTotal").asInt()).isEqualTo(1);
        assertThat(english.path("vocabDueToday").asInt()).isEqualTo(1);
        assertThat(english.path("practiceMinutes30d").asInt()).isEqualTo(20);
        assertThat(english.path("booksReading").asInt()).isEqualTo(1);
        assertThat(english.path("readingMinutesToday").asInt()).isEqualTo(25);

        // Career
        postJson("/api/v1/career-goals", user, "{\"title\":\"Become backend engineer\",\"status\":\"ACTIVE\"}");
        postJson("/api/v1/career-skills", user, "{\"name\":\"Java\",\"category\":\"PROGRAMMING\",\"currentLevel\":4,\"targetLevel\":5}");
        JsonNode career = getJson("/api/v1/career/overview", user);
        assertThat(career.path("activeGoals").asInt()).isEqualTo(1);
        assertThat(career.path("skillsTotal").asInt()).isEqualTo(1);
        // invalid GitHub username rejected without outbound call
        mockMvc.perform(get("/api/v1/career/github?username=bad%20name!").cookie(user.cookie())).andExpect(status().isBadRequest());

        // Digital wellness: focus session
        JsonNode focus = postJson("/api/v1/focus-sessions/start", user, "{\"title\":\"Deep study\",\"category\":\"STUDY\",\"plannedMinutes\":25}");
        mockMvc.perform(web(post("/api/v1/focus-sessions/start"), user).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Second\",\"plannedMinutes\":10}"))
                .andExpect(status().isConflict());
        postJson("/api/v1/focus-sessions/" + focus.path("id").asLong() + "/distraction", user, "");
        JsonNode completedFocus = postJson("/api/v1/focus-sessions/" + focus.path("id").asLong() + "/complete", user, "{\"actualMinutes\":25}");
        assertThat(completedFocus.path("status").asText()).isEqualTo("COMPLETED");
        assertThat(completedFocus.path("distractionCount").asInt()).isEqualTo(1);
        postJson("/api/v1/digital-usage", user, "{\"logDate\":\"" + today + "\",\"category\":\"SOCIAL_MEDIA\",\"appName\":\"Demo app\",\"minutes\":40}");
        JsonNode wellness = getJson("/api/v1/digital-wellness/overview", user);
        assertThat(wellness.path("focusSessions30d").asInt()).isEqualTo(1);
        assertThat(wellness.path("usageMinutes").asInt()).isEqualTo(40);

        // Social
        postJson("/api/v1/social-commitments", user, "{\"title\":\"Friend's birthday\",\"personName\":\"Rahim\",\"type\":\"BIRTHDAY\",\"eventDate\":\"" + LocalDate.parse(today).plusDays(3) + "\",\"recurringYearly\":true}");
        JsonNode upcoming = getJson("/api/v1/social-commitments/upcoming?days=30", user);
        assertThat(upcoming.size()).isEqualTo(1);
        assertThat(upcoming.get(0).path("daysUntil").asInt()).isEqualTo(3);

        // Personal development
        postJson("/api/v1/journal-entries", user, "{\"entryDate\":\"" + today + "\",\"title\":\"Good day\",\"content\":\"Finished my study block and exercised.\",\"mood\":4,\"energy\":4}");
        postJson("/api/v1/self-assessments", user, "{\"assessmentDate\":\"" + today + "\",\"discipline\":4,\"confidence\":3,\"emotionalControl\":4,\"communication\":3,\"responsibility\":5}");
        postJson("/api/v1/achievements", user, "{\"title\":\"Finished first project\",\"achievedDate\":\"" + today + "\"}");
        JsonNode personal = getJson("/api/v1/personal-development/overview", user);
        assertThat(personal.path("journalTotal").asInt()).isEqualTo(1);
        assertThat(personal.path("achievementsCount").asInt()).isEqualTo(1);
        assertThat(personal.path("avgScores").path("discipline").asDouble()).isEqualTo(4.0);
    }
}
