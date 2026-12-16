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
import java.time.Instant;

@Entity
@Table(name = "academic_chapters")
@Getter
@Setter
@NoArgsConstructor
public class AcademicChapter implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotNull
    private Long subjectId;

    @NotBlank
    @Size(max = 180)
    private String title;

    @Min(0)
    private Integer chapterNumber;

    private String status = "NOT_STARTED";

    private String difficulty = "MEDIUM";

    @DecimalMin("0")
    private BigDecimal estimatedHours;

    private Instant completedAt;

    @Size(max = 600)
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
