package com.lifora.api.social;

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
import java.time.LocalTime;
import java.time.Instant;

@Entity
@Table(name = "social_commitments")
@Getter
@Setter
@NoArgsConstructor
public class SocialCommitment implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 180)
    private String title;

    @Size(max = 120)
    private String personName;

    @Size(max = 80)
    private String relationship;

    private String type = "COMMITMENT";

    private LocalDate eventDate;

    private LocalTime eventTime;

    private boolean recurringYearly = false;

    @Min(0)
    @Max(90)
    private Integer reminderDaysBefore = 1;

    @Size(max = 600)
    private String notes;

    private boolean completed = false;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
