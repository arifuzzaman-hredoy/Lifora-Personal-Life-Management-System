package com.lifora.api.care;

import com.lifora.api.common.OwnedRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PersonalCareLogRepository extends OwnedRepository<PersonalCareLog> {
    Optional<PersonalCareLog> findByTaskIdAndLogDate(Long taskId, LocalDate logDate);
    List<PersonalCareLog> findByUserIdAndLogDate(Long userId, LocalDate logDate);
}
