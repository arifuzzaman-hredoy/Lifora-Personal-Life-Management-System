package com.lifora.api.automation;

import com.lifora.api.common.ApiException;
import com.lifora.api.common.OwnedCrudService;
import com.lifora.api.common.OwnedRepository;
import com.lifora.api.user.PreferenceService;
import jakarta.validation.Validator;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Service
public class AutomationRuleService extends OwnedCrudService<AutomationRule> {
    private final AutomationRuleRepository ruleRepository;
    private final PreferenceService preferenceService;

    public AutomationRuleService(AutomationRuleRepository repo, Validator validator, PreferenceService preferenceService) {
        super(repo, validator);
        this.ruleRepository = repo;
        this.preferenceService = preferenceService;
    }

    @Override
    public AutomationRule create(AutomationRule body, Long userId) {
        body.setId(null);
        body.setUserId(userId);
        normalizeAndValidate(body, userId, null);
        return repo.save(body);
    }

    @Override
    public AutomationRule update(Long id, AutomationRule body, Long userId) {
        AutomationRule existing = get(id, userId);
        BeanUtils.copyProperties(body, existing, "id", "userId", "createdAt", "updatedAt", "lastRunAt", "nextRunAt");
        normalizeAndValidate(existing, userId, id);
        return repo.save(existing);
    }

    public AutomationRule setEnabled(Long userId, Long id, boolean enabled) {
        AutomationRule rule = get(id, userId);
        rule.setEnabled(enabled);
        if (enabled && AutomationSupport.isScheduledTrigger(rule.getTriggerType()) && rule.getScheduleCron() != null) {
            rule.setNextRunAt(AutomationSupport.nextRun(rule.getScheduleCron(), rule.getTimezone(), Instant.now()));
        }
        return repo.save(rule);
    }

    private void normalizeAndValidate(AutomationRule rule, Long userId, Long existingId) {
        rule.setName(rule.getName() == null ? null : rule.getName().trim());
        String trigger = rule.getTriggerType() == null ? "" : rule.getTriggerType().trim().toUpperCase(Locale.ROOT);
        String action = rule.getActionType() == null ? "" : rule.getActionType().trim().toUpperCase(Locale.ROOT);
        rule.setTriggerType(trigger);
        rule.setActionType(action);
        if (!AutomationSupport.TRIGGER_TYPES.contains(trigger)) {
            throw ApiException.badRequest("Unsupported triggerType. Allowed: " + String.join(", ", AutomationSupport.TRIGGER_TYPES));
        }
        if (!AutomationSupport.ACTION_TYPES.contains(action)) {
            throw ApiException.badRequest("Unsupported actionType. Allowed: " + String.join(", ", AutomationSupport.ACTION_TYPES));
        }
        String level = rule.getPermissionLevel() == null ? "L2" : rule.getPermissionLevel().trim().toUpperCase(Locale.ROOT);
        if (!java.util.Set.of("L0", "L1", "L2", "L3", "L4").contains(level)) throw ApiException.badRequest("permissionLevel must be L0-L4");
        rule.setPermissionLevel(level);
        if (rule.getTimezone() == null || rule.getTimezone().isBlank()) {
            rule.setTimezone(preferenceService.getOrCreate(userId).getTimezone());
        }
        try {
            java.time.ZoneId.of(rule.getTimezone());
        } catch (Exception e) {
            throw ApiException.badRequest("Invalid timezone: " + rule.getTimezone());
        }
        if (rule.getTriggerConfig() == null) rule.setTriggerConfig(new LinkedHashMap<>());
        if (rule.getActionConfig() == null) rule.setActionConfig(new LinkedHashMap<>());
        rule.setUserId(userId);

        if (AutomationSupport.isScheduledTrigger(trigger)) {
            if (rule.getScheduleCron() == null || rule.getScheduleCron().isBlank()) {
                throw ApiException.badRequest("scheduleCron is required for scheduled triggers");
            }
            rule.setScheduleCron(rule.getScheduleCron().trim());
            AutomationSupport.parseCron(rule.getScheduleCron());
            Instant now = Instant.now();
            rule.setNextRunAt(rule.isEnabled() ? AutomationSupport.nextRun(rule.getScheduleCron(), rule.getTimezone(), now) : null);
        } else {
            rule.setScheduleCron(null);
            rule.setNextRunAt(null);
        }
        validate(rule);
    }
}
