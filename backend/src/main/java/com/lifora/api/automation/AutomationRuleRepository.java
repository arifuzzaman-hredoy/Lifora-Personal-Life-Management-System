package com.lifora.api.automation;

import com.lifora.api.common.OwnedRepository;

import java.time.Instant;
import java.util.List;

public interface AutomationRuleRepository extends OwnedRepository<AutomationRule> {
    List<AutomationRule> findByEnabledTrueAndNextRunAtLessThanEqualOrderByNextRunAtAsc(Instant now);
    List<AutomationRule> findByUserIdAndEnabledTrueAndTriggerType(Long userId, String triggerType);
}
