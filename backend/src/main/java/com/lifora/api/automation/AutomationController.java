package com.lifora.api.automation;

import com.lifora.api.automation.AutomationSupport.Decision;
import com.lifora.api.common.ApiException;
import com.lifora.api.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/automations")
@RequiredArgsConstructor
public class AutomationController {
    private final AutomationRuleRepository ruleRepository;
    private final AutomationExecutionRepository executionRepository;
    private final AutomationRuleService ruleService;
    private final AutomationEngine engine;

    @GetMapping
    public List<AutomationRule> list(@AuthenticationPrincipal AuthUser user) {
        List<AutomationRule> rules = new ArrayList<>(ruleRepository.findByUserId(user.id()));
        rules.sort(Comparator.comparing(AutomationRule::getId, Comparator.nullsLast(Comparator.naturalOrder())));
        return rules;
    }

    @GetMapping("/{id}")
    public AutomationRule get(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return require(id, user.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AutomationRule create(@Valid @RequestBody AutomationRule body, @AuthenticationPrincipal AuthUser user) {
        return ruleService.create(body, user.id());
    }

    @PutMapping("/{id}")
    public AutomationRule update(@PathVariable Long id, @Valid @RequestBody AutomationRule body, @AuthenticationPrincipal AuthUser user) {
        return ruleService.update(id, body, user.id());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        ruleRepository.delete(require(id, user.id()));
    }

    public record ToggleRequest(Boolean enabled) {}

    @PostMapping("/{id}/toggle")
    public AutomationRule toggle(@PathVariable Long id, @RequestBody(required = false) ToggleRequest request, @AuthenticationPrincipal AuthUser user) {
        AutomationRule rule = require(id, user.id());
        boolean target = request != null && request.enabled() != null ? request.enabled() : !rule.isEnabled();
        return ruleService.setEnabled(user.id(), id, target);
    }

    @PostMapping("/{id}/run")
    public AutomationExecution run(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean confirm, @AuthenticationPrincipal AuthUser user) {
        return engine.runNow(user.id(), id, confirm);
    }

    @GetMapping("/executions")
    public List<AutomationExecution> executions(@RequestParam(required = false) Long ruleId, @AuthenticationPrincipal AuthUser user) {
        if (ruleId != null) {
            require(ruleId, user.id());
            return executionRepository.findTop50ByUserIdAndRuleIdOrderByIdDesc(user.id(), ruleId);
        }
        return executionRepository.findTop100ByUserIdOrderByIdDesc(user.id());
    }

    @GetMapping("/{id}/executions")
    public List<AutomationExecution> ruleExecutions(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        require(id, user.id());
        return executionRepository.findTop50ByUserIdAndRuleIdOrderByIdDesc(user.id(), id);
    }

    @GetMapping("/summary")
    public Map<String, Object> summary(@AuthenticationPrincipal AuthUser user) {
        List<AutomationRule> rules = ruleRepository.findByUserId(user.id());
        List<AutomationExecution> executions = executionRepository.findByUserId(user.id());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalRules", rules.size());
        out.put("enabledRules", rules.stream().filter(AutomationRule::isEnabled).count());
        out.put("totalExecutions", executions.size());
        out.put("successful", executions.stream().filter(e -> "SUCCESS".equals(e.getStatus())).count());
        out.put("failed", executions.stream().filter(e -> "FAILED".equals(e.getStatus())).count());
        out.put("skipped", executions.stream().filter(e -> "SKIPPED".equals(e.getStatus())).count());
        out.put("pendingConfirmation", executions.stream().filter(e -> "PENDING_CONFIRMATION".equals(e.getStatus())).count());
        out.put("nextRunAt", rules.stream().filter(r -> r.isEnabled() && r.getNextRunAt() != null)
                .map(AutomationRule::getNextRunAt).min(Comparator.naturalOrder()).orElse(null));
        return out;
    }

    @GetMapping("/meta")
    public Map<String, Object> meta() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("triggerTypes", List.of(
                Map.of("value", "SCHEDULED", "label", "Scheduled (cron)"),
                Map.of("value", "OVERDUE_TASKS", "label", "Overdue tasks check"),
                Map.of("value", "DEADLINE_ALERTS", "label", "Deadline alerts"),
                Map.of("value", "CONFLICT_CHECK", "label", "Schedule conflict check"),
                Map.of("value", "DAILY_SUMMARY", "label", "Daily summary"),
                Map.of("value", "WEEKLY_REPORT", "label", "Weekly report"),
                Map.of("value", "TASK_COMPLETED", "label", "When a task is completed")));
        out.put("actionTypes", List.of(
                Map.of("value", "CREATE_NOTIFICATION", "label", "Create notification"),
                Map.of("value", "CREATE_TASK", "label", "Create task"),
                Map.of("value", "DAILY_BRIEFING", "label", "Daily briefing"),
                Map.of("value", "OVERDUE_TASK_ALERT", "label", "Overdue task alert"),
                Map.of("value", "DEADLINE_ALERT", "label", "Deadline alert"),
                Map.of("value", "CONFLICT_ALERT", "label", "Conflict alert"),
                Map.of("value", "DAILY_SUMMARY", "label", "Daily summary"),
                Map.of("value", "WEEKLY_REPORT", "label", "Weekly report")));
        out.put("permissionLevels", List.of(
                Map.of("value", "L0", "label", "L0 · Read-only", "description", "Can read data only. No automatic actions are executed."),
                Map.of("value", "L1", "label", "L1 · Analyze & recommend", "description", "Can generate reports, summaries, alerts and recommendations."),
                Map.of("value", "L2", "label", "L2 · Create & modify tasks", "description", "Can create notifications and tasks on your behalf."),
                Map.of("value", "L3", "label", "L3 · Approved automations", "description", "Runs the specific automation you configured and enabled."),
                Map.of("value", "L4", "label", "L4 · Explicit confirmation", "description", "Sensitive actions. Never runs silently; requires manual confirmation each time.")));
        Map<String, String> examples = new LinkedHashMap<>();
        examples.put("scheduledCron", "0 0 7 * * * = every day at 07:00 (6 fields: sec min hour day month weekday)");
        examples.put("createNotificationConfig", "{\"title\":\"...\",\"message\":\"...\",\"actionUrl\":\"/tasks\",\"priority\":\"NORMAL\"}");
        examples.put("createTaskConfig", "{\"title\":\"...\",\"priority\":\"MEDIUM\",\"category\":\"...\",\"dueInDays\":0}");
        out.put("examples", examples);
        out.put("permissionPreview", Map.of(
                "L0", Decision.DENY.name(), "L4", Decision.REQUIRES_CONFIRMATION.name()));
        return out;
    }

    private AutomationRule require(Long id, Long userId) {
        return ruleRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Automation rule not found"));
    }
}
