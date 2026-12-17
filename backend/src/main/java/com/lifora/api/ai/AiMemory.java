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
 * A user-specific memory the assistant may use in later conversations.
 * Memories are always owner-scoped and can be inspected, edited or deleted by the user.
 */
@Entity
@Table(name = "ai_memories")
@Getter
@Setter
@NoArgsConstructor
public class AiMemory implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 2000)
    @Column(nullable = false, length = 2000)
    private String content;

    @Size(max = 60)
    private String category = "GENERAL";

    @Size(max = 40)
    private String source = "USER";

    @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(5)
    @Column(nullable = false)
    private int importance = 3;

    /** Set only when the owner explicitly confirms the memory; never guessed. */
    @Column(name = "last_confirmed_at")
    private Instant lastConfirmedAt;

    private boolean confirmed = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
