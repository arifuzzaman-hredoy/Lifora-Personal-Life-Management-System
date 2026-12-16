package com.lifora.api.health;

import com.lifora.api.common.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;

@Entity
@Table(name = "workout_exercises")
@Getter
@Setter
@NoArgsConstructor
public class WorkoutExercise implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotNull
    private Long workoutId;

    private Long exerciseId;

    @NotBlank
    @Size(max = 120)
    private String exerciseName;

    @Min(0)
    @Max(100)
    private Integer sets;

    @Min(0)
    @Max(1000)
    private Integer reps;

    @Column(precision = 6, scale = 2)
    private BigDecimal weightKg;

    @Min(0)
    @Max(1440)
    private Integer durationMinutes;

    @Size(max = 300)
    private String notes;

}
