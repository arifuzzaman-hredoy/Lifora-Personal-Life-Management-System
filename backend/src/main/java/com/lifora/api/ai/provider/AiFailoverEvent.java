package com.lifora.api.ai.provider;

import com.lifora.api.common.OwnedEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** One automatic provider/model switch, kept for the failover dashboard history. */
@Entity
@Table(name = "ai_failover_events")
@Getter
@Setter
@NoArgsConstructor
public class AiFailoverEvent implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Size(max = 40)
    @Column(name = "from_provider", length = 40)
    private String fromProvider;

    @Size(max = 200)
    @Column(name = "from_model", length = 200)
    private String fromModel;

    @Size(max = 40)
    @Column(name = "to_provider", length = 40)
    private String toProvider;

    @Size(max = 200)
    @Column(name = "to_model", length = 200)
    private String toModel;

    @Size(max = 40)
    @Column(length = 40)
    private String reason;

    @Size(max = 300)
    @Column(length = 300)
    private String detail;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;
}
