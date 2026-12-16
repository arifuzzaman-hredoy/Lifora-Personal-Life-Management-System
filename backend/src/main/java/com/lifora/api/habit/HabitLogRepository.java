package com.lifora.api.habit;

import com.lifora.api.common.OwnedRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HabitLogRepository extends OwnedRepository<HabitLog> {
    Optional<HabitLog> findByHabitIdAndLogDate(Long habitId, LocalDate logDate);
    List<HabitLog> findByUserIdAndLogDateBetween(Long userId, LocalDate from, LocalDate to);
    List<HabitLog> findByUserIdAndLogDate(Long userId, LocalDate logDate);
    void deleteByHabitId(Long habitId);
}
