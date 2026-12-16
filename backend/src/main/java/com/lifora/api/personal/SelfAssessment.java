package com.lifora.api.personal;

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
@Table(name = "self_assessments")
@Getter
@Setter
@NoArgsConstructor
public class SelfAssessment implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotNull
    private LocalDate assessmentDate;

    @Min(1)
    @Max(10)
    private Integer discipline = 5;

    @Min(1)
    @Max(10)
    private Integer confidence = 5;

    @Min(1)
    @Max(10)
    private Integer emotionalControl = 5;

    @Min(1)
    @Max(10)
    private Integer communication = 5;

    @Min(1)
    @Max(10)
    private Integer responsibility = 5;

    @Column(columnDefinition = "TEXT")
    private String reflection;

    @Column(columnDefinition = "TEXT")
    private String improvementPlan;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
