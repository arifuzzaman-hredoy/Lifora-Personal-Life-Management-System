package com.lifora.api.ai.provider;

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

/** A model discovered (or curated) for one of the user's provider configurations. */
@Entity
@Table(name = "ai_provider_models")
@Getter
@Setter
@NoArgsConstructor
public class AiProviderModel implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "provider_config_id", nullable = false)
    private Long providerConfigId;

    @NotBlank
    @Size(max = 40)
    @Column(nullable = false, length = 40)
    private String provider;

    @NotBlank
    @Size(max = 200)
    @Column(name = "model_id", nullable = false, length = 200)
    private String modelId;

    @Size(max = 200)
    @Column(name = "display_name")
    private String displayName;

    @Column(name = "context_window")
    private Long contextWindow;

    @Column(name = "supports_tools", nullable = false)
    private boolean supportsTools;

    @Column(name = "supports_reasoning", nullable = false)
    private boolean supportsReasoning;

    @Column(nullable = false)
    private boolean multimodal;

    /** null means unknown: never assume a model is free. */
    private Boolean free;

    @Column(name = "free_verified_at")
    private Instant freeVerifiedAt;

    @Size(max = 20)
    @Column(nullable = false, length = 20)
    private String source = "DISCOVERED";

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
