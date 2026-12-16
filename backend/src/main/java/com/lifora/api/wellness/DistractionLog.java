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
@Table(name = "distraction_logs")
@Getter
@Setter
@NoArgsConstructor
public class DistractionLog implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    private Instant occurredAt;

    @Size(max = 300)
    private String triggerNote;

    @Size(max = 160)
    private String activity;

    @Min(0)
    @Max(1440)
    private Integer durationMinutes = 5;

    @Size(max = 300)
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

}
