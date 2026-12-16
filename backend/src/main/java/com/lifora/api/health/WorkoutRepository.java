package com.lifora.api.health;

import com.lifora.api.common.OwnedRepository;

import java.time.LocalDate;
import java.util.List;

public interface WorkoutRepository extends OwnedRepository<Workout> {
    List<Workout> findByUserIdAndWorkoutDateBetweenOrderByWorkoutDateDesc(Long userId, LocalDate from, LocalDate to);
}
