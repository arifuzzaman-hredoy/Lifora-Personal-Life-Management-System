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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;

@Entity
@Table(name = "meals")
@Getter
@Setter
@NoArgsConstructor
public class Meal implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotNull
    private LocalDate mealDate;

    @NotBlank
    private String mealType;

    @NotBlank
    @Size(max = 400)
    private String description;

    @Min(0)
    @Max(20000)
    private Integer calories;

    @DecimalMin("0")
    @Column(name = "protein_g")
    private BigDecimal proteinG;

    @Size(max = 400)
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
