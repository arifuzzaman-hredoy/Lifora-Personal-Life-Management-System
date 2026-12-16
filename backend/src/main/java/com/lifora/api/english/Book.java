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
@Table(name = "books")
@Getter
@Setter
@NoArgsConstructor
public class Book implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @NotBlank
    @Size(max = 200)
    private String title;

    @Size(max = 140)
    private String author;

    @Min(1)
    private Integer totalPages;

    @Min(0)
    private Integer currentPage = 0;

    private String status = "TO_READ";

    @Size(max = 40)
    private String category;

    @Min(1)
    @Max(5)
    private Integer rating;

    private LocalDate startedAt;

    private LocalDate completedAt;

    @Size(max = 600)
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

}
