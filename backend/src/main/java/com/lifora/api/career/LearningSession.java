package com.lifora.api.career;

import com.lifora.api.common.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.Instant;

@Entity
@Table(name = "learning_sessions")
@Getter
@Setter
@NoArgsConstructor
public class LearningSession implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    private Long skillId;

    @NotBlank
    @Size(max = 180)
    private String title;

    @NotNull
    private LocalDate sessionDate;

    @Min(1)
    @Max(1440)
    private Integer durationMinutes = 30;

    @Size(max = 300)
    private String resource;

    @Size(max = 600)
    private String notes;

    private boolean completed = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
