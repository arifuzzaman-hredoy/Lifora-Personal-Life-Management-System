package com.lifora.api.automation;

import com.lifora.api.common.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.util.Map;
import java.time.Instant;

@Entity
@Table(name = "automation_rules")
@Getter
@Setter
@NoArgsConstructor
public class AutomationRule implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 160)
    private String name;

    @Size(max = 400)
    private String description;

    @NotBlank
    private String triggerType;

    @Convert(converter = JsonMapConverter.class)
    @Column(columnDefinition = "TEXT")
    private Map<String, Object> triggerConfig;

    @NotBlank
    private String actionType;

    @Convert(converter = JsonMapConverter.class)
    @Column(columnDefinition = "TEXT")
    private Map<String, Object> actionConfig;

    @Size(max = 80)
    private String scheduleCron;

    @Size(max = 64)
    private String timezone = "Asia/Dhaka";

    @Pattern(regexp = "L[0-4]", message = "permissionLevel must be L0-L4")
    private String permissionLevel = "L2";

    private boolean enabled = true;

    private Instant lastRunAt;

    private Instant nextRunAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
