package com.lifora.api.wellness;

import com.lifora.api.common.OwnedRepository;

public interface FocusSessionRepository extends OwnedRepository<FocusSession> {
    java.util.Optional<FocusSession> findFirstByUserIdAndStatusOrderByIdDesc(Long userId, String status);
}
