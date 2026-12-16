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

import java.util.List;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Instant;

@Entity
@Table(name = "workouts")
@Getter
@Setter
@NoArgsConstructor
public class Workout implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 160)
    private String title;

    @NotNull
    private LocalDate workoutDate;

    private LocalTime startTime;

    @Min(1)
    @Max(1440)
    private Integer durationMinutes = 30;

    private String workoutType = "STRENGTH";

    private String intensity = "MODERATE";

    @Min(0)
    @Max(20000)
    private Integer caloriesBurned;

    private String status = "PLANNED";

    @Size(max = 600)
    private String notes;

    @Transient
    private List<WorkoutExercise> exercises;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
