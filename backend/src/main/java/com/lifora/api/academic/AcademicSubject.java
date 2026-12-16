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
@Table(name = "academic_subjects")
@Getter
@Setter
@NoArgsConstructor
public class AcademicSubject implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 140)
    private String name;

    @Size(max = 30)
    private String code;

    @Size(max = 140)
    private String institution;

    @Size(max = 40)
    private String semester;

    @DecimalMin("0")
    @Column(precision = 4, scale = 1)
    private BigDecimal credit;

    @Size(max = 100)
    private String teacher;

    @Size(max = 10)
    private String targetGrade;

    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
