package com.lifora.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifora.api.automation.AutomationEngine;
import com.lifora.api.automation.AutomationExecution;
import com.lifora.api.automation.AutomationRule;
import com.lifora.api.automation.AutomationRuleRepository;
import com.lifora.api.automation.AutomationExecutionRepository;
import com.lifora.api.automation.AutomationSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AutomationNotificationAiIntegrationTest extends IntegrationTestSupport {
    @Autowired AutomationEngine engine;
    @Autowired AutomationRuleRepository ruleRepository;
    @Autowired AutomationExecutionRepository executionRepository;

    @Test
    void permissionLevelsAreEnforced_andL4RequiresConfirmation() throws Exception {
        TestUser user = register("permissions");

        // L1 cannot create tasks
        JsonNode l1 = postJson("/api/v1/automations", user, "{\"name\":\"L1 task attempt\",\"triggerType\":\"SCHEDULED\",\"actionType\":\"CREATE_TASK\",\"scheduleCron\":\"0 0 6 * * *\",\"permissionLevel\":\"L1\",\"actionConfig\":{\"title\":\"Should not exist\"}}");
        JsonNode blocked = postJson("/api/v1/automations/" + l1.path("id").asLong() + "/run", user, "");
        assertThat(blocked.path("status").asText()).isEqualTo("SKIPPED");
        assertThat(getJson("/api/v1/tasks", user).toString()).doesNotContain("Should not exist");

        // L0 cannot even notify
        JsonNode l0 = postJson("/api/v1/automations", user, "{\"name\":\"L0 read only\",\"triggerType\":\"SCHEDULED\",\"actionType\":\"CREATE_NOTIFICATION\",\"scheduleCron\":\"0 0 6 * * *\",\"permissionLevel\":\"L0\",\"actionConfig\":{\"title\":\"Nope\"}}");
        assertThat(postJson("/api/v1/automations/" + l0.path("id").asLong() + "/run", user, "").path("status").asText()).isEqualTo("SKIPPED");

        // L2 can create a task
        JsonNode l2 = postJson("/api/v1/automations", user, "{\"name\":\"L2 create task\",\"triggerType\":\"SCHEDULED\",\"actionType\":\"CREATE_TASK\",\"scheduleCron\":\"0 0 6 * * *\",\"permissionLevel\":\"L2\",\"actionConfig\":{\"title\":\"Weekly planning\",\"priority\":\"HIGH\",\"dueInDays\":1,\"category\":\"Planning\"}}");
        JsonNode ok = postJson("/api/v1/automations/" + l2.path("id").asLong() + "/run", user, "");
        assertThat(ok.path("status").asText()).isEqualTo("SUCCESS");
        assertThat(getJson("/api/v1/tasks", user).toString()).contains("Weekly planning");

        // L4 requires confirmation
        JsonNode l4 = postJson("/api/v1/automations", user, "{\"name\":\"L4 sensitive\",\"triggerType\":\"SCHEDULED\",\"actionType\":\"CREATE_NOTIFICATION\",\"scheduleCron\":\"0 0 6 * * *\",\"permissionLevel\":\"L4\",\"actionConfig\":{\"title\":\"Sensitive notice\",\"message\":\"Needs confirmation\"}}");
        long l4Id = l4.path("id").asLong();
        mockMvc.perform(web(post("/api/v1/automations/" + l4Id + "/run"), user)).andExpect(status().isBadRequest());
        JsonNode confirmed = postJson("/api/v1/automations/" + l4Id + "/run?confirm=true", user, "");
        assertThat(confirmed.path("status").asText()).isEqualTo("SUCCESS");
        assertThat(getJson("/api/v1/notifications", user).toString()).contains("Sensitive notice");

        // Scheduler path never silently executes L4 -> recorded as PENDING_CONFIRMATION
        AutomationRule rule = ruleRepository.findByIdAndUserId(l4Id, user.id()).orElseThrow();
        AutomationExecution pending = engine.execute(rule, "test-slot-1", "SCHEDULER", false, Map.of());
        assertThat(pending.getStatus()).isEqualTo("PENDING_CONFIRMATION");
        // Dedup: same dedup key returns null
        assertThat(engine.execute(rule, "test-slot-1", "SCHEDULER", false, Map.of())).isNull();

        // Invalid cron / types are rejected
        mockMvc.perform(web(post("/api/v1/automations"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bad cron\",\"triggerType\":\"SCHEDULED\",\"actionType\":\"CREATE_NOTIFICATION\",\"scheduleCron\":\"not a cron\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(web(post("/api/v1/automations"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bad type\",\"triggerType\":\"MAGIC\",\"actionType\":\"CREATE_NOTIFICATION\",\"scheduleCron\":\"0 0 6 * * *\"}"))
                .andExpect(status().isBadRequest());

        // Meta + summary endpoints
        assertThat(getJson("/api/v1/automations/meta", user).path("permissionLevels").size()).isEqualTo(5);
        JsonNode summary = getJson("/api/v1/automations/summary", user);
        assertThat(summary.path("totalRules").asInt()).isGreaterThanOrEqualTo(11 + 4);
        assertThat(summary.path("pendingConfirmation").asInt()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void scheduledRuleDedup_andTaskCompletedEventRule() throws Exception {
        TestUser user = register("automation");
        // Create a scheduled notification rule and execute its slot twice -> only one notification
        JsonNode ruleJson = postJson("/api/v1/automations", user, "{\"name\":\"Hydration nudge\",\"triggerType\":\"SCHEDULED\",\"actionType\":\"CREATE_NOTIFICATION\",\"scheduleCron\":\"0 0 * * * *\",\"permissionLevel\":\"L2\",\"actionConfig\":{\"title\":\"Drink water\",\"message\":\"Hydration check\",\"actionUrl\":\"/health\",\"priority\":\"NORMAL\"}}");
        AutomationRule rule = ruleRepository.findByIdAndUserId(ruleJson.path("id").asLong(), user.id()).orElseThrow();
        assertThat(rule.getNextRunAt()).isNotNull();
        AutomationExecution first = engine.execute(rule, "sched:2026-01-01T09:00", "SCHEDULER", false, Map.of());
        assertThat(first.getStatus()).isEqualTo("SUCCESS");
        AutomationExecution second = engine.execute(rule, "sched:2026-01-01T09:00", "SCHEDULER", false, Map.of());
        assertThat(second).isNull();
        long waterNotifications = 0;
        for (JsonNode n : getJson("/api/v1/notifications", user).path("items")) if ("Drink water".equals(n.path("title").asText())) waterNotifications++;
        assertThat(waterNotifications).isEqualTo(1);

        // Event rule: TASK_COMPLETED -> notification with task title
        postJson("/api/v1/automations", user, "{\"name\":\"Celebrate done tasks\",\"triggerType\":\"TASK_COMPLETED\",\"actionType\":\"CREATE_NOTIFICATION\",\"permissionLevel\":\"L2\",\"actionConfig\":{\"title\":\"Task completed\",\"message\":\"Great job finishing: {title}\",\"actionUrl\":\"/tasks\"}}");
        JsonNode task = postJson("/api/v1/tasks", user, "{\"title\":\"Finish LIFORA docs\"}");
        postJson("/api/v1/tasks/" + task.path("id").asLong() + "/complete", user, "");
        JsonNode notifications = getJson("/api/v1/notifications", user);
        assertThat(notifications.toString()).contains("Great job finishing: Finish LIFORA docs");

        // Toggle rule off -> event shouldn't fire again for a new task
        JsonNode rules = getJson("/api/v1/automations", user);
        long eventRuleId = -1;
        for (JsonNode r : rules) if ("TASK_COMPLETED".equals(r.path("triggerType").asText())) eventRuleId = r.path("id").asLong();
        assertThat(eventRuleId).isPositive();
        JsonNode toggled = postJson("/api/v1/automations/" + eventRuleId + "/toggle", user, "{\"enabled\":false}");
        assertThat(toggled.path("enabled").asBoolean()).isFalse();
        JsonNode task2 = postJson("/api/v1/tasks", user, "{\"title\":\"Second finished task\"}");
        postJson("/api/v1/tasks/" + task2.path("id").asLong() + "/complete", user, "");
        assertThat(getJson("/api/v1/notifications", user).toString()).doesNotContain("Second finished task");

        // Run seeded DAILY_SUMMARY rule via run-now
        JsonNode seeded = getJson("/api/v1/automations", user);
        long summaryRuleId = -1;
        for (JsonNode r : seeded) if ("DAILY_SUMMARY".equals(r.path("actionType").asText())) summaryRuleId = r.path("id").asLong();
        JsonNode summaryRun = postJson("/api/v1/automations/" + summaryRuleId + "/run", user, "");
        assertThat(summaryRun.path("status").asText()).isEqualTo("SUCCESS");
        assertThat(getJson("/api/v1/notifications", user).toString()).contains("Daily summary");

        // Permission helper unit checks
        assertThat(AutomationSupport.checkPermission("L0", "CREATE_NOTIFICATION")).isEqualTo(AutomationSupport.Decision.DENY);
        assertThat(AutomationSupport.checkPermission("L1", "CREATE_NOTIFICATION")).isEqualTo(AutomationSupport.Decision.ALLOW);
        assertThat(AutomationSupport.checkPermission("L1", "CREATE_TASK")).isEqualTo(AutomationSupport.Decision.DENY);
        assertThat(AutomationSupport.checkPermission("L2", "CREATE_TASK")).isEqualTo(AutomationSupport.Decision.ALLOW);
        assertThat(AutomationSupport.checkPermission("L4", "CREATE_TASK")).isEqualTo(AutomationSupport.Decision.REQUIRES_CONFIRMATION);
        assertThat(AutomationSupport.nextRun("0 0 7 * * *", "Asia/Dhaka", Instant.parse("2026-01-01T00:00:00Z"))).isNotNull();
    }

    @Test
    void notificationCenterLifecycle() throws Exception {
        TestUser user = register("notify");
        disableQuietHours(user);

        // Manual notification + test notification
        JsonNode created = postJson("/api/v1/notifications", user, "{\"title\":\"Call bank\",\"message\":\"Before 4pm\",\"priority\":\"HIGH\",\"actionUrl\":\"/tasks\"}");
        assertThat(created.path("id").asLong()).isPositive();
        assertThat(created.path("deliveredAt").isNull()).isFalse();
        postJson("/api/v1/notifications/test", user, "");

        JsonNode feed = getJson("/api/v1/notifications", user);
        assertThat(feed.path("items").size()).isGreaterThanOrEqualTo(2);
        assertThat(feed.path("unreadCount").asInt()).isGreaterThanOrEqualTo(2);
        assertThat(getJson("/api/v1/notifications?unreadOnly=true", user).path("items").size()).isGreaterThanOrEqualTo(2);

        long id = created.path("id").asLong();
        JsonNode read = objectMapper.readTree(mockMvc.perform(web(patch("/api/v1/notifications/" + id + "/read"), user)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"read\":true}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(read.path("read").asBoolean()).isTrue();
        assertThat(read.path("readAt").isNull()).isFalse();

        // Snooze moves it back to unread and schedules in the future
        JsonNode snoozed = postJson("/api/v1/notifications/" + id + "/snooze", user, "{\"minutes\":30}");
        assertThat(snoozed.path("read").asBoolean()).isFalse();
        assertThat(snoozed.path("deliveredAt").isNull()).isTrue();
        assertThat(snoozed.path("snoozedUntil").isNull()).isFalse();
        mockMvc.perform(web(post("/api/v1/notifications/" + id + "/snooze"), user).contentType(MediaType.APPLICATION_JSON).content("{\"minutes\":5,\"until\":\"2020-01-01T00:00:00Z\"}"))
                .andExpect(status().isBadRequest());

        // Read all
        JsonNode readAll = postJson("/api/v1/notifications/read-all", user, "");
        assertThat(readAll.path("updated").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(getJson("/api/v1/notifications", user).path("unreadCount").asInt()).isZero();

        // Scheduled future notification is not delivered immediately; delivery service delivers it when due
        MvcResult futureRes = mockMvc.perform(web(post("/api/v1/notifications"), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Future reminder\",\"message\":\"Later\",\"scheduledAt\":\"" + Instant.now().plusSeconds(3600) + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        JsonNode future = objectMapper.readTree(futureRes.getResponse().getContentAsString());
        assertThat(future.path("deliveredAt").isNull()).isTrue();

        // Desktop channel endpoints
        JsonNode pending = getJson("/api/v1/notifications/desktop/pending", user);
        assertThat(pending.isArray()).isTrue();
        mockMvc.perform(web(post("/api/v1/notifications/desktop/" + id + "/ack"), user)).andExpect(status().isNoContent());

        // Web push subscribe/unsubscribe (keys not configured in tests so public key is disabled)
        JsonNode key = getJson("/api/v1/notifications/push/public-key", user);
        assertThat(key.path("enabled").asBoolean()).isFalse();
        String pushEndpoint = "https://fcm.googleapis.com/fcm/send/junit-notification-center";
        String p256dh = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[65]);
        String auth = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]);
        postJson("/api/v1/notifications/push/subscribe", user,
                objectMapper.writeValueAsString(Map.of("endpoint", pushEndpoint, "p256dh", p256dh, "auth", auth)));
        JsonNode status = getJson("/api/v1/notifications/channels/status", user);
        assertThat(status.path("inApp").asBoolean()).isTrue();
        assertThat(status.path("webPushConfigured").asBoolean()).isFalse();
        assertThat(status.path("webPushSubscriptions").asInt()).isEqualTo(1);
        assertThat(status.path("telegramConfigured").asBoolean()).isFalse();
        assertThat(status.path("emailConfigured").asBoolean()).isFalse();
        postJson("/api/v1/notifications/push/unsubscribe", user, objectMapper.writeValueAsString(Map.of("endpoint", pushEndpoint)));
        assertThat(getJson("/api/v1/notifications/channels/status", user).path("webPushSubscriptions").asInt()).isZero();

        // Delete
        mockMvc.perform(web(delete("/api/v1/notifications/" + id), user)).andExpect(status().isNoContent());
        assertThat(getJson("/api/v1/notifications", user).toString()).doesNotContain("Call bank");
    }

    @Test
    void aiAssistant_localEngineUsesRealData() throws Exception {
        TestUser user = register("ai");
        JsonNode status = getJson("/api/v1/ai/status", user);
        assertThat(status.path("localEngine").asBoolean()).isTrue();
        assertThat(status.path("mode").asText()).isEqualTo("local");

        // Create a conversation and send a natural-language task creation request
        String question = "Add task Revise chapter 3 tomorrow at 6pm high priority";
        String body = objectMapper.writeValueAsString(Map.of("content", question));
        MvcResult res = mockMvc.perform(web(post("/api/v1/ai/chat"), user).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        JsonNode chat = objectMapper.readTree(res.getResponse().getContentAsString());
        long conversationId = chat.path("conversation").path("id").asLong();
        String reply = chat.path("assistantMessage").path("content").asText();
        assertThat(reply).contains("Task created").contains("Revise chapter 3");
        assertThat(chat.path("assistantMessage").path("provider").asText()).isEqualTo("local");

        // The task really exists in the DB via the tasks API
        JsonNode tasks = getJson("/api/v1/tasks", user);
        JsonNode created = null;
        for (JsonNode t : tasks) if (t.path("title").asText().contains("Revise chapter 3")) created = t;
        assertThat(created).isNotNull();
        assertThat(created.path("priority").asText()).isEqualTo("HIGH");
        assertThat(created.path("dueTime").asText()).startsWith("18:00");

        // Follow-up in the same conversation: plan my day should include the created task
        MvcResult res2 = mockMvc.perform(web(post("/api/v1/ai/conversations/" + conversationId + "/messages"), user)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(Map.of("content", "Plan my day"))))
                .andExpect(status().isOk()).andReturn();
        JsonNode chat2 = objectMapper.readTree(res2.getResponse().getContentAsString());
        assertThat(chat2.path("assistantMessage").path("content").asText()).contains("Revise chapter 3");

        // Weekly report intent
        JsonNode weekly = objectMapper.readTree(mockMvc.perform(web(post("/api/v1/ai/chat"), user).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "How was my week?"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(weekly.path("assistantMessage").path("content").asText()).contains("Weekly report");

        // Help intent
        JsonNode help = objectMapper.readTree(mockMvc.perform(web(post("/api/v1/ai/chat"), user).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "What can you do?"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(help.path("assistantMessage").path("content").asText()).contains("Plan my day");

        // Misbehaving user cannot access another user's conversation
        TestUser other = register("ai-other");
        mockMvc.perform(get("/api/v1/ai/conversations/" + conversationId).cookie(other.cookie())).andExpect(status().isNotFound());
        mockMvc.perform(web(post("/api/v1/ai/conversations/" + conversationId + "/messages"), other)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(Map.of("content", "hi"))))
                .andExpect(status().isNotFound());

        // Conversation management
        JsonNode conversations = getJson("/api/v1/ai/conversations", user);
        assertThat(conversations.size()).isGreaterThanOrEqualTo(2);
        mockMvc.perform(web(patch("/api/v1/ai/conversations/" + conversationId), user).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Renamed chat\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Renamed chat"));
        JsonNode detail = getJson("/api/v1/ai/conversations/" + conversationId, user);
        assertThat(detail.path("messages").size()).isEqualTo(4);
        mockMvc.perform(web(delete("/api/v1/ai/conversations/" + conversationId), user)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/ai/conversations/" + conversationId).cookie(user.cookie())).andExpect(status().isNotFound());

        // Blank message rejected
        mockMvc.perform(web(post("/api/v1/ai/chat"), user).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"\"}"))
                .andExpect(status().isBadRequest());
    }
}
