package com.lifora.api.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifora.api.audit.AuditService;
import com.lifora.api.common.ApiException;
import com.lifora.api.goal.Goal;
import com.lifora.api.goal.GoalRepository;
import com.lifora.api.habit.Habit;
import com.lifora.api.habit.HabitRepository;
import com.lifora.api.task.Task;
import com.lifora.api.task.TaskRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Allowlisted assistant tools. The AI can only reach the operations implemented here; there is no
 * raw SQL, shell or arbitrary HTTP access. Deletions are staged as pending actions and executed
 * only after the owner confirms them.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiToolService {
    static final int EXPIRY_MINUTES = 15;

    private final TaskRepository taskRepository;
    private final HabitRepository habitRepository;
    private final GoalRepository goalRepository;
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
        try {
            Matcher m = Pattern.compile("^(confirm|cancel)\\s+(?:action\\s+)?#?(\\d+)$").matcher(lower.trim());
            if (m.matches()) {
                long id = Long.parseLong(m.group(2));
                if ("confirm".equals(m.group(1))) {
                    AiPendingAction action = confirm(userId, id, null);
                    return new ToolReply(true, "Done. " + action.getResultMessage(), null);
                }
                cancel(userId, id);
                return new ToolReply(true, "Cancelled pending action #" + id + ". Nothing was changed.", null);
            }

            if (lower.matches("^(show|list)\\s+(my\\s+)?pending actions?$")) {
                return new ToolReply(true, pendingList(userId), null);
            }

            m = Pattern.compile("^(delete|remove)\\s+(task|habit|goal)\\s+#?(\\d+)$").matcher(lower.trim());
            if (m.matches()) {
                return requestDelete(userId, m.group(2), Long.parseLong(m.group(3)));
            }

            m = Pattern.compile("^(complete|finish|done)\\s+task\\s+#?(\\d+)$").matcher(lower.trim());
            if (m.matches()) {
                long id = Long.parseLong(m.group(2));
                Task task = taskRepository.findByIdAndUserId(id, userId)
                        .orElseThrow(() -> ApiException.notFound("Task #" + id + " not found"));
                task.setStatus("DONE");
                task.setCompletedAt(Instant.now());
                taskRepository.save(task);
                auditService.log(userId, "AI_TASK_COMPLETE", "TASK", String.valueOf(id), "Task completed through the AI assistant");
                return new ToolReply(true, "Task #" + id + " marked as done: **" + task.getTitle() + "**.", null);
            }

            m = Pattern.compile("^(show|list)\\s+(my\\s+)?tasks?$").matcher(lower.trim());
            if (m.matches()) {
                List<Task> tasks = taskRepository.findByUserId(userId).stream()
                        .filter(t -> t.getStatus() == null || (!"DONE".equalsIgnoreCase(t.getStatus()) && !"CANCELLED".equalsIgnoreCase(t.getStatus())))
                        .limit(15).toList();
                if (tasks.isEmpty()) return new ToolReply(true, "You have no open tasks.", null);
                StringBuilder sb = new StringBuilder("**Your open tasks**\n");
                for (Task task : tasks) {
                    sb.append("- #").append(task.getId()).append(" ").append(task.getTitle())
                            .append(task.getDueDate() != null ? " _(" + task.getDueDate() + ")_" : "")
                            .append(" [").append(task.getPriority()).append("]\n");
                }
                sb.append("\nSay `complete task <id>` or `delete task <id>` to act on one.");
                return new ToolReply(true, sb.toString(), null);
            }
        } catch (ApiException e) {
            return new ToolReply(true, "I couldn't do that: " + e.getMessage(), null);
        } catch (Exception e) {
            log.warn("AI tool failed: {}", e.getClass().getSimpleName());
            return new ToolReply(true, "I couldn't do that right now. Please try again.", null);
        }
        return ToolReply.none();
    }

    // ------------------------------------------------------------------ delete workflow

    private ToolReply requestDelete(Long userId, String kind, long id) throws Exception {
        String title = switch (kind) {
            case "task" -> taskRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Task #" + id + " not found")).getTitle();
            case "habit" -> habitRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Habit #" + id + " not found")).getName();
            case "goal" -> goalRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Goal #" + id + " not found")).getTitle();
            default -> throw ApiException.badRequest("Unsupported record type");
        };
        String summary = "Delete " + kind + " #" + id + " \"" + title + "\"";
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", id);
        payload.put("title", title);
        AiPendingAction action = request(userId, "DELETE_" + kind.toUpperCase(Locale.ROOT), summary, payload);
        return new ToolReply(true, "This action needs your confirmation: **" + summary + "**.\n\nReply `confirm " + action.getId()
                + "` to execute it or `cancel " + action.getId() + "` to keep the record. The request expires in " + EXPIRY_MINUTES + " minutes.", action.getId());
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

    /** Re-validates ownership and executes the allowlisted action. */
    private String execute(Long userId, AiPendingAction action) {
        try {
            JsonNode payload = objectMapper.readTree(action.getPayload());
            long id = payload.path("id").asLong();
            String title = payload.path("title").asText("");
            switch (action.getActionType()) {
                case "DELETE_TASK" -> {
                    Task task = taskRepository.findByIdAndUserId(id, userId)
                            .orElseThrow(() -> ApiException.notFound("Task no longer exists"));
                    taskRepository.delete(task);
                    return "Task \"" + task.getTitle() + "\" deleted.";
                }
                case "DELETE_HABIT" -> {
                    Habit habit = habitRepository.findByIdAndUserId(id, userId)
                            .orElseThrow(() -> ApiException.notFound("Habit no longer exists"));
                    habitRepository.delete(habit);
                    return "Habit \"" + habit.getName() + "\" deleted.";
                }
                case "DELETE_GOAL" -> {
                    Goal goal = goalRepository.findByIdAndUserId(id, userId)
                            .orElseThrow(() -> ApiException.notFound("Goal no longer exists"));
                    goalRepository.delete(goal);
                    return "Goal \"" + goal.getTitle() + "\" deleted.";
                }
                default -> throw ApiException.badRequest("Unsupported action type");
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.badRequest("Action failed: " + e.getClass().getSimpleName());
        }
    }
}
