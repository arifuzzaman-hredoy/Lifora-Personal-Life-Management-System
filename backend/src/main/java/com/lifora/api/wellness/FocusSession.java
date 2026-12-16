package com.lifora.api.wellness;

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
@Table(name = "focus_sessions")
@Getter
@Setter
@NoArgsConstructor
public class FocusSession implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 160)
    private String title;

    @Size(max = 40)
    private String category;

    @NotNull
    private Instant startAt;

    @Min(1)
    @Max(480)
    private Integer plannedMinutes = 25;

    @Min(0)
    @Max(480)
    private Integer actualMinutes;

    @Min(0)
    private Integer distractionCount = 0;

    private String status = "ACTIVE";

    @Size(max = 400)
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
