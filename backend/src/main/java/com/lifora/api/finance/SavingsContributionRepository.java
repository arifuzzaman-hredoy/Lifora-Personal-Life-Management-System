package com.lifora.api.finance;

import com.lifora.api.common.OwnedRepository;

import java.util.List;

public interface SavingsContributionRepository extends OwnedRepository<SavingsContribution> {
    List<SavingsContribution> findByUserIdAndGoalIdOrderByContributionDateDescIdDesc(Long userId, Long goalId);
}
