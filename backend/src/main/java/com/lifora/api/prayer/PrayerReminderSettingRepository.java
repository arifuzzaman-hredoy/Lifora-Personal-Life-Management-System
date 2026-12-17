package com.lifora.api.prayer;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PrayerReminderSettingRepository extends JpaRepository<PrayerReminderSetting, Long> {
    Optional<PrayerReminderSetting> findByUserId(Long userId);
    List<PrayerReminderSetting> findByFajrMinutesIsNotNullOrDhuhrMinutesIsNotNullOrAsrMinutesIsNotNullOrMaghribMinutesIsNotNullOrIshaMinutesIsNotNull();
}
