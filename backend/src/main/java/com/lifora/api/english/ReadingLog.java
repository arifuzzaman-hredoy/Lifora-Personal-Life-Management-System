package com.lifora.api.english;

import com.lifora.api.common.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.Instant;

@Entity
@Table(name = "reading_logs")
@Getter
@Setter
@NoArgsConstructor
public class ReadingLog implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotNull
    private Long bookId;

    @NotNull
    private LocalDate logDate;

    @Min(0)
    private Integer pagesRead = 0;

    @Min(0)
    @Max(1440)
    private Integer minutes = 0;

    @Size(max = 400)
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

}
