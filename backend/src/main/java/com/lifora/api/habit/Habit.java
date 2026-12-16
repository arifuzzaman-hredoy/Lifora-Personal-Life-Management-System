package com.lifora.api.habit;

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
@Table(name = "habits")
@Getter
@Setter
@NoArgsConstructor
public class Habit implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 140)
    private String name;

    @Size(max = 600)
    private String description;

    @Size(max = 40)
    private String category;

    private String frequency = "DAILY";

    @Min(1)
    @Max(100)
    private Integer targetPerPeriod = 1;

    private LocalTime reminderTime;

    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
