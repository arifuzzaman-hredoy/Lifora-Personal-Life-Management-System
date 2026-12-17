package com.lifora.api.ai.provider;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.lifora.api.common.OwnedEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/**
 * A user's configuration for one AI provider (one or more per provider are allowed, e.g. two keys).
 * The API key is only stored encrypted; {@link #apiKeyMask} is what the frontend may display.
 */
@Entity
@Table(name = "ai_provider_configs")
@Getter
@Setter
@NoArgsConstructor
public class AiProviderConfig implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 40)
    @Column(nullable = false, length = 40)
    private String provider;

    @Size(max = 80)
    private String label;

    @JsonIgnore
    @Column(name = "api_key_encrypted", columnDefinition = "TEXT")
    private String apiKeyEncrypted;

    @Size(max = 40)
    @Column(name = "api_key_mask")
    private String apiKeyMask;

    @JsonIgnore
    @Column(name = "config_json", columnDefinition = "TEXT")
    private String configJson;

    @Column(nullable = false)
    private boolean enabled = true;

    @Min(1) @Max(1000)
    @Column(nullable = false)
    private int priority = 100;

    @Size(max = 20)
    @Column(nullable = false, length = 20)
    private String status = "UNCONFIGURED";

    @Size(max = 300)
    @Column(name = "last_error")
    private String lastError;

    @Column(name = "last_tested_at")
    private Instant lastTestedAt;

    @Column(name = "cooldown_until")
    private Instant cooldownUntil;

    @Column(name = "quota_exhausted_until")
    private Instant quotaExhaustedUntil;

    @Column(name = "request_count", nullable = false)
    private long requestCount;

    @Column(name = "failure_count", nullable = false)
    private long failureCount;

    @Column(name = "rate_limit_count", nullable = false)
    private long rateLimitCount;

    @Column(name = "last_success_at")
    private Instant lastSuccessAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
