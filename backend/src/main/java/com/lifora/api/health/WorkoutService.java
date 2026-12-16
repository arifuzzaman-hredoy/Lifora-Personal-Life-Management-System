package com.lifora.api.health;

import com.lifora.api.common.ApiException;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class WorkoutService {
    private final WorkoutRepository workoutRepository;
    private final WorkoutExerciseRepository workoutExerciseRepository;
    private final ExerciseRepository exerciseRepository;
    private final Validator validator;

    public List<Workout> list(Long userId) {
        List<Workout> workouts = workoutRepository.findByUserIdOrderByIdDesc(userId);
        workouts.forEach(w -> w.setExercises(workoutExerciseRepository.findByUserIdAndWorkoutIdOrderByIdAsc(userId, w.getId())));
        return workouts;
    }

    public Workout get(Long userId, Long id) {
        Workout w = workoutRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Workout not found"));
        w.setExercises(workoutExerciseRepository.findByUserIdAndWorkoutIdOrderByIdAsc(userId, id));
        return w;
    }

    @Transactional
    public Workout create(Long userId, Workout body) {
        body.setId(null);
        body.setUserId(userId);
        validateMain(body);
        Workout saved = workoutRepository.save(body);
        saveExercises(userId, saved.getId(), body.getExercises());
        return get(userId, saved.getId());
    }

    @Transactional
    public Workout update(Long userId, Long id, Workout body) {
        Workout existing = workoutRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Workout not found"));
        BeanUtils.copyProperties(body, existing, "id", "userId", "createdAt", "updatedAt", "exercises");
        validateMain(existing);
        Workout saved = workoutRepository.save(existing);
        List<WorkoutExercise> old = workoutExerciseRepository.findByUserIdAndWorkoutIdOrderByIdAsc(userId, id);
        workoutExerciseRepository.deleteAll(old);
        workoutExerciseRepository.flush();
        saveExercises(userId, saved.getId(), body.getExercises());
        return get(userId, saved.getId());
    }

    @Transactional
    public void delete(Long userId, Long id) {
        Workout existing = workoutRepository.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Workout not found"));
        List<WorkoutExercise> old = workoutExerciseRepository.findByUserIdAndWorkoutIdOrderByIdAsc(userId, id);
        workoutExerciseRepository.deleteAll(old);
        workoutRepository.delete(existing);
    }

    private void validateMain(Workout w) {
        var violations = validator.validate(w);
        if (!violations.isEmpty()) {
            throw ApiException.badRequest(violations.stream().map(v -> v.getPropertyPath() + ": " + v.getMessage()).findFirst().orElse("Invalid workout"));
        }
    }

    private void saveExercises(Long userId, Long workoutId, List<WorkoutExercise> exercises) {
        if (exercises == null) return;
        List<WorkoutExercise> toSave = new ArrayList<>();
        for (WorkoutExercise e : exercises) {
            if (e == null) continue;
            if (e.getExerciseId() != null && (e.getExerciseName() == null || e.getExerciseName().isBlank())) {
                exerciseRepository.findById(e.getExerciseId()).ifPresent(ex -> e.setExerciseName(ex.getName()));
            }
            if (e.getExerciseName() == null || e.getExerciseName().isBlank()) {
                throw ApiException.badRequest("Each workout exercise needs an exercise name or exerciseId");
            }
            e.setId(null);
            e.setUserId(userId);
            e.setWorkoutId(workoutId);
            var violations = validator.validate(e);
            if (!violations.isEmpty()) {
                throw ApiException.badRequest(violations.stream().map(v -> v.getPropertyPath() + ": " + v.getMessage()).findFirst().orElse("Invalid workout exercise"));
            }
            toSave.add(e);
        }
        workoutExerciseRepository.saveAll(toSave);
    }
}
