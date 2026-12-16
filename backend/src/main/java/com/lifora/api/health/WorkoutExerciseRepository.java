package com.lifora.api.health;

import com.lifora.api.common.OwnedRepository;

import java.util.List;

public interface WorkoutExerciseRepository extends OwnedRepository<WorkoutExercise> {
    List<WorkoutExercise> findByUserIdAndWorkoutIdOrderByIdAsc(Long userId, Long workoutId);
}
