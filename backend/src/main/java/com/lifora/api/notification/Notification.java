package com.lifora.api.notification;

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
@Table(name = "notifications")
@Getter
@Setter
@NoArgsConstructor
public class Notification implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 180)
    private String title;

    @NotBlank
    @Column(columnDefinition = "TEXT")
    private String message;

    private String type = "REMINDER";

    private String priority = "NORMAL";

    @Size(max = 300)
    private String actionUrl;

    @Column(name = "is_read")
    private boolean read = false;

    private Instant readAt;

    private Instant scheduledAt;

    private Instant deliveredAt;

    private Instant snoozedUntil;

    private Instant webPushSentAt;

    private Instant desktopDeliveredAt;

    private Instant telegramSentAt;

    private Instant emailSentAt;

    private String source = "SYSTEM";

    @Size(max = 120)
    private String sourceRef;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    void applyDefaults() {
        if (scheduledAt == null) scheduledAt = Instant.now();
    }
}
