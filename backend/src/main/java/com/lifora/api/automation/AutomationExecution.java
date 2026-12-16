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

import java.time.Instant;

@Entity
@Table(name = "automation_executions")
@Getter
@Setter
@NoArgsConstructor
public class AutomationExecution implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotNull
    private Long ruleId;

    private Instant executedAt;

    private String status = "SUCCESS";

    private String triggerSource = "SCHEDULER";

    @Size(max = 600)
    private String resultMessage;

    @NotBlank
    @Size(max = 180)
    private String dedupKey;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

}
