package com.lifora.api.prayer;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "prayer_reminder_settings")
@Getter
@Setter
@NoArgsConstructor
public class PrayerReminderSetting {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    /** Minutes before the prayer (0 = at prayer time); null disables the reminder. */
    private Integer fajrMinutes;
    private Integer dhuhrMinutes;
    private Integer asrMinutes;
    private Integer maghribMinutes;
    private Integer ishaMinutes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    public boolean anyEnabled() {
        return fajrMinutes != null || dhuhrMinutes != null || asrMinutes != null || maghribMinutes != null || ishaMinutes != null;
    }

    public Integer minutesFor(String prayer) {
        return switch (prayer) {
            case "Fajr" -> fajrMinutes;
            case "Dhuhr" -> dhuhrMinutes;
            case "Asr" -> asrMinutes;
            case "Maghrib" -> maghribMinutes;
            case "Isha" -> ishaMinutes;
            default -> null;
        };
    }
}
