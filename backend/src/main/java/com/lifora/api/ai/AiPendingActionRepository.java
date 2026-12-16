package com.lifora.api.ai;

import com.lifora.api.common.OwnedRepository;

import java.util.List;
import java.util.Optional;

public interface AiPendingActionRepository extends OwnedRepository<AiPendingAction> {
    List<AiPendingAction> findByUserIdAndStatusOrderByIdDesc(Long userId, String status);

    Optional<AiPendingAction> findFirstByUserIdAndActionTypeAndSummaryAndStatus(Long userId, String actionType, String summary, String status);
}
