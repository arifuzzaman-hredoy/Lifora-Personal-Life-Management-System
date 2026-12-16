package com.lifora.api.academic;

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
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Instant;

@Entity
@Table(name = "academic_exams")
@Getter
@Setter
@NoArgsConstructor
public class AcademicExam implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    private Long subjectId;

    @NotBlank
    @Size(max = 180)
    private String title;

    @NotNull
    private LocalDate examDate;

    private LocalTime startTime;

    @Min(0)
    private Integer durationMinutes;

    @Size(max = 120)
    private String location;

    @Column(columnDefinition = "TEXT")
    private String syllabus;

    private String status = "UPCOMING";

    @DecimalMin("0")
    private BigDecimal score;

    @DecimalMin("0")
    private BigDecimal totalMarks;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
