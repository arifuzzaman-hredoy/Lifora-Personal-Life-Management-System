package com.lifora.api.automation;

import com.lifora.api.common.OwnedRepository;

import java.util.List;

public interface AutomationExecutionRepository extends OwnedRepository<AutomationExecution> {
    boolean existsByRuleIdAndDedupKey(Long ruleId, String dedupKey);
    List<AutomationExecution> findTop100ByUserIdOrderByIdDesc(Long userId);
    List<AutomationExecution> findTop50ByUserIdAndRuleIdOrderByIdDesc(Long userId, Long ruleId);
    long countByUserIdAndStatus(Long userId, String status);
}
