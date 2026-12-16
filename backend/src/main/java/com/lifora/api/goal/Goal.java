package com.lifora.api.goal;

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
import java.time.Instant;

@Entity
@Table(name = "goals")
@Getter
@Setter
@NoArgsConstructor
public class Goal implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 180)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Size(max = 40)
    private String category;

    @NotNull
    @DecimalMin("0.01")
    private BigDecimal targetValue = new BigDecimal("100");

    private BigDecimal currentValue = BigDecimal.ZERO;

    @Size(max = 30)
    private String unit = "%";

    private LocalDate startDate;

    private LocalDate targetDate;

    private String status = "ACTIVE";

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
