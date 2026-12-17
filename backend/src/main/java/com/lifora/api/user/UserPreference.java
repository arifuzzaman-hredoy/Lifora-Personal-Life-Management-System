package com.lifora.api.user;

import com.lifora.api.common.OwnedEntity;
import com.lifora.api.common.StringListConverter;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.List;

@Entity
@Table(name = "user_preferences")
@Getter
@Setter
@NoArgsConstructor
public class UserPreference implements OwnedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Pattern(regexp = "en|bn", message = "Interface language must be en or bn")
    @Column(name = "interface_language", nullable = false, length = 8)
    private String interfaceLanguage = "en";

    @Size(max = 32)
    @Column(name = "date_format", nullable = false, length = 32)
    private String dateFormat = "dd MMM yyyy";

    @Pattern(regexp = "12h|24h", message = "Time format must be 12h or 24h")
    @Column(name = "time_format", nullable = false, length = 8)
    private String timeFormat = "12h";

    @Size(max = 64)
    @Column(nullable = false, length = 64)
    private String timezone = "Asia/Dhaka";

    @Size(max = 8)
    @Column(nullable = false, length = 8)
    private String currency = "BDT";

    @Column(name = "week_start", nullable = false, length = 12)
    private String weekStart = "MONDAY";

    @Size(max = 160)
    private String location;

    @Size(max = 60)
    @Column(name = "primary_language")
    private String primaryLanguage = "Bangla";

    @Size(max = 60)
    @Column(name = "secondary_language")
    private String secondaryLanguage = "English";

    @Size(max = 600)
    private String bio;

    @Size(max = 500)
    @Column(name = "avatar_url")
    private String avatarUrl;

    @Column(name = "dashboard_widgets", columnDefinition = "TEXT")
    @Convert(converter = StringListConverter.class)
    private List<String> dashboardWidgets;

    @Column(name = "in_app_enabled", nullable = false)
    private boolean inAppEnabled = true;

    @Column(name = "web_push_enabled", nullable = false)
    private boolean webPushEnabled = false;

    @Column(name = "desktop_enabled", nullable = false)
    private boolean desktopEnabled = true;

    @Column(name = "telegram_enabled", nullable = false)
    private boolean telegramEnabled = false;

    @Column(name = "email_enabled", nullable = false)
    private boolean emailEnabled = false;

    @Column(name = "quiet_hours_enabled", nullable = false)
    private boolean quietHoursEnabled = true;

    @Column(name = "quiet_hours_start", nullable = false, length = 5)
    private String quietHoursStart = "22:00";

    @Column(name = "quiet_hours_end", nullable = false, length = 5)
    private String quietHoursEnd = "07:00";

    @Size(max = 64)
    @Column(name = "telegram_chat_id")
    private String telegramChatId;

    @Min(0) @Max(100)
    @Column(name = "reading_goal_books_per_month", nullable = false)
    private int readingGoalBooksPerMonth = 1;

    @Min(0) @Max(1440)
    @Column(name = "reading_goal_minutes_per_day", nullable = false)
    private int readingGoalMinutesPerDay = 20;

    @Column(name = "ai_provider_enabled", nullable = false)
    private boolean aiProviderEnabled = true;

    @Size(max = 300)
    @Column(name = "ai_base_url")
    private String aiBaseUrl;

    @Size(max = 100)
    @Column(name = "ai_model")
    private String aiModel;

    @Column(name = "ai_auto_provider_switch", nullable = false)
    private boolean aiAutoProviderSwitch = true;

    @Column(name = "ai_auto_model_switch", nullable = false)
    private boolean aiAutoModelSwitch = true;

    @Column(name = "ai_free_only", nullable = false)
    private boolean aiFreeOnly = true;

    @Column(name = "ai_local_fallback", nullable = false)
    private boolean aiLocalFallback = true;

    @Min(0) @Max(10)
    @Column(name = "ai_max_retries", nullable = false)
    private int aiMaxRetries = 2;

    @Min(5) @Max(3600)
    @Column(name = "ai_cooldown_seconds", nullable = false)
    private int aiCooldownSeconds = 60;

    @Size(max = 40)
    @Column(name = "ai_preferred_provider")
    private String aiPreferredProvider;

    @Column(name = "ai_active_provider_config_id")
    private Long aiActiveProviderConfigId;

    @Size(max = 200)
    @Column(name = "ai_active_model")
    private String aiActiveModel;

    @Size(max = 80)
    @Column(name = "github_username")
    private String githubUsername;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    public static List<String> defaultWidgets() {
        return new java.util.ArrayList<>(List.of("schedule", "tasks", "habits", "health", "academics", "career", "finance", "reminders", "summary"));
    }
}
