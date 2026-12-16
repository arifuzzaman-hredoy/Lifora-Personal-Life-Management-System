package com.lifora.api.personalprofile;

import com.lifora.api.common.OwnedEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One centralized personal profile per user. Modules and the AI assistant read from this record
 * instead of asking for the same personal information again.
 */
@Entity
@Table(name = "personal_profiles")
@Getter
@Setter
@NoArgsConstructor
public class PersonalProfile implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    // ---------------------------------------------------------------- identity & contact
    @Size(max = 80)
    private String preferredName;

    private LocalDate dateOfBirth;

    @Size(max = 20)
    private String gender;

    @Size(max = 10)
    private String bloodGroup;

    @Size(max = 60)
    private String nationality;

    @Size(max = 80)
    private String country;

    @Size(max = 80)
    private String city;

    @Size(max = 300)
    private String presentAddress;

    @Size(max = 300)
    private String permanentAddress;

    @Size(max = 30)
    private String phone;

    @Size(max = 30)
    private String emergencyContact;

    @Column(columnDefinition = "TEXT")
    private String bio;

    // ---------------------------------------------------------------- family
    @Size(max = 120)
    private String fatherName;

    @Size(max = 30)
    private String fatherPhone;

    @Size(max = 120)
    private String motherName;

    @Size(max = 30)
    private String motherPhone;

    @Size(max = 120)
    private String siblingName;

    private LocalDate siblingBirthDate;

    @Size(max = 600)
    private String familyNotes;

    // ---------------------------------------------------------------- education
    @Size(max = 160)
    private String institution;

    @Size(max = 120)
    private String department;

    @Size(max = 20)
    private String technologyCode;

    @Size(max = 40)
    private String semester;

    @Size(max = 40)
    private String shift;

    @Min(1950)
    @Max(2100)
    private Integer admissionYear;

    @Min(1950)
    @Max(2100)
    private Integer expectedGraduation;

    @Size(max = 160)
    private String sscInstitution;

    @Size(max = 40)
    private String sscGroup;

    @DecimalMin("0.0")
    @DecimalMax("5.0")
    private BigDecimal sscGpa;

    @DecimalMin("0.0")
    @DecimalMax("5.0")
    private BigDecimal targetGpa;

    @Size(max = 600)
    private String academicNotes;

    // ---------------------------------------------------------------- career & social profiles
    @Size(max = 60)
    private String employmentStatus;

    @Size(max = 120)
    private String currentPosition;

    @Size(max = 120)
    private String currentCompany;

    @Size(max = 300)
    private String careerGoal;

    @Size(max = 300)
    private String portfolioUrl;

    @Size(max = 300)
    private String linkedinUrl;

    @Size(max = 300)
    private String facebookUrl;

    @Size(max = 300)
    private String instagramUrl;

    // ---------------------------------------------------------------- health & fitness
    @DecimalMin("0.0")
    @DecimalMax("300.0")
    private BigDecimal heightCm;

    @DecimalMin("0.0")
    @DecimalMax("500.0")
    private BigDecimal weightKg;

    @DecimalMin("0.0")
    @DecimalMax("500.0")
    private BigDecimal targetWeightKg;

    @Size(max = 300)
    private String allergies;

    @Size(max = 300)
    private String fitnessGoal;

    // ---------------------------------------------------------------- prayer & daily rhythm
    @Size(max = 80)
    private String prayerCity;

    @Size(max = 80)
    private String prayerCountry;

    @Min(0)
    @Max(20)
    private Integer prayerMethod;

    @Min(0)
    @Max(1)
    private Integer prayerAsrSchool;

    @Min(0)
    @Max(180)
    private Integer wakeBeforeFajrMinutes;

    private Boolean prayerRemindersEnabled;

    // ---------------------------------------------------------------- money & purpose
    @DecimalMin("0.0")
    private BigDecimal monthlyBudgetBdt;

    @Size(max = 600)
    private String financialNotes;

    @Size(max = 600)
    private String lifeMission;

    @Size(max = 600)
    private String relationshipNotes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
