package com.lifora.api.integration;

import com.fasterxml.jackson.annotation.JsonIgnore;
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

/** A user's own integration credentials (Gmail SMTP or Telegram). Secrets are encrypted. */
@Entity
@Table(name = "integration_settings", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "type"}))
@Getter
@Setter
@NoArgsConstructor
public class IntegrationSetting implements OwnedEntity {
    public static final String GMAIL = "GMAIL";
    public static final String TELEGRAM = "TELEGRAM";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 20)
    @Column(nullable = false, length = 20)
    private String type;

    @JsonIgnore
    @Column(name = "config_json", columnDefinition = "TEXT")
    private String configJson;

    @JsonIgnore
    @Column(name = "secret_encrypted", columnDefinition = "TEXT")
    private String secretEncrypted;

    @Size(max = 40)
    @Column(name = "secret_mask")
    private String secretMask;

    @Column(nullable = false)
    private boolean enabled = true;

    @Size(max = 20)
    @Column(nullable = false, length = 20)
    private String status = "NOT_CONFIGURED";

    @Size(max = 300)
    @Column(name = "last_error")
    private String lastError;

    @Column(name = "last_tested_at")
    private Instant lastTestedAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
