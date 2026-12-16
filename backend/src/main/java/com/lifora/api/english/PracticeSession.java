package com.lifora.api.english;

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
@Table(name = "practice_sessions")
@Getter
@Setter
@NoArgsConstructor
public class PracticeSession implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    private String practiceType;

    @NotBlank
    @Size(max = 180)
    private String title;

    @Size(max = 300)
    private String resource;

    @NotNull
    private LocalDate sessionDate;

    @Min(1)
    @Max(1440)
    private Integer durationMinutes = 15;

    @Min(0)
    @Max(100)
    private Integer score;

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
