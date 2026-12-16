package com.lifora.api.routine;

import com.lifora.api.common.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalTime;
import java.time.Instant;

@Entity
@Table(name = "activities")
@Getter
@Setter
@NoArgsConstructor
public class Activity implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    private Long routineId;

    @NotBlank
    @Size(max = 160)
    private String title;

    @Size(max = 600)
    private String description;

    @NotBlank
    @Pattern(regexp = "[1-7](,[1-7])*", message = "daysOfWeek must be a comma-separated list of 1-7")
    private String daysOfWeek = "1,2,3,4,5,6,7";

    @NotNull
    private LocalTime startTime;

    @NotNull
    private LocalTime endTime;

    @Size(max = 40)
    private String category;

    @Size(max = 120)
    private String location;

    private boolean active = true;

    @Min(0)
    @Max(1440)
    private Integer reminderMinutes = 10;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
