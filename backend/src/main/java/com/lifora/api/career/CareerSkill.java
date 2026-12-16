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

import java.time.Instant;

@Entity
@Table(name = "career_skills")
@Getter
@Setter
@NoArgsConstructor
public class CareerSkill implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 120)
    private String name;

    @Size(max = 40)
    private String category;

    @Min(1)
    @Max(5)
    private Integer currentLevel = 1;

    @Min(1)
    @Max(5)
    private Integer targetLevel = 5;

    private String status = "LEARNING";

    @Size(max = 400)
    private String resourceUrl;

    @Size(max = 600)
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
