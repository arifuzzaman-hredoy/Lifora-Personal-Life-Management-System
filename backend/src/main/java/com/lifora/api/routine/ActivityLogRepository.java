package com.lifora.api.routine;

import com.lifora.api.common.OwnedRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ActivityLogRepository extends OwnedRepository<ActivityLog> {
    Optional<ActivityLog> findByActivityIdAndLogDate(Long activityId, LocalDate logDate);
    List<ActivityLog> findByUserIdAndLogDateBetweenOrderByLogDateDesc(Long userId, LocalDate from, LocalDate to);
    List<ActivityLog> findByUserIdAndLogDate(Long userId, LocalDate logDate);
}
