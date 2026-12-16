package com.lifora.api.personal;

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
@Table(name = "journal_entries")
@Getter
@Setter
@NoArgsConstructor
public class JournalEntry implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotNull
    private LocalDate entryDate;

    @Size(max = 160)
    private String title;

    @NotBlank
    @Column(columnDefinition = "TEXT")
    private String content;

    @Min(1)
    @Max(5)
    private Integer mood = 3;

    @Min(1)
    @Max(5)
    private Integer energy = 3;

    @Column(columnDefinition = "TEXT")
    private String gratitude;

    @Column(columnDefinition = "TEXT")
    private String wins;

    @Column(columnDefinition = "TEXT")
    private String challenges;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
