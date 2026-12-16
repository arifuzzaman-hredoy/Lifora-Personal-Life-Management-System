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
@Table(name = "career_projects")
@Getter
@Setter
@NoArgsConstructor
public class CareerProject implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 160)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Size(max = 300)
    private String techStack;

    @Size(max = 400)
    private String repoUrl;

    @Size(max = 400)
    private String liveUrl;

    private String status = "PLANNED";

    private LocalDate startDate;

    private LocalDate endDate;

    @Min(0)
    @Max(100)
    private Integer progress = 0;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
