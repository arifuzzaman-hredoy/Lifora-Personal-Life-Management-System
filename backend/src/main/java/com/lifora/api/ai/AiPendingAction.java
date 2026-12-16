package com.lifora.api.ai;

import com.lifora.api.common.OwnedEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/**
 * A sensitive assistant action waiting for the user's explicit confirmation.
 * Payloads are validated again and re-scoped to the owner when executed.
 */
@Entity
@Table(name = "ai_pending_actions")
@Getter
@Setter
@NoArgsConstructor
public class AiPendingAction implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 60)
    @Column(name = "action_type", nullable = false)
    private String actionType;

    @NotBlank
    @Size(max = 600)
    @Column(nullable = false)
    private String summary;

    @NotBlank
    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Size(max = 20)
    private String status = "PENDING";

    private Instant expiresAt;

    private Instant executedAt;

    @Size(max = 600)
    private String resultMessage;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
