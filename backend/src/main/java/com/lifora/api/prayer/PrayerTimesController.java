package com.lifora.api.prayer;

import com.lifora.api.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/prayer-times")
@RequiredArgsConstructor
public class PrayerTimesController {
    private final PrayerTimesService service;
    private final PrayerReminderService reminderService;

    @GetMapping
    public PrayerTimesService.PrayerDay day(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @AuthenticationPrincipal AuthUser user) {
        return service.day(user.id(), date);
    }

    @GetMapping("/reminders")
    public PrayerReminderService.ReminderSettings reminders(@AuthenticationPrincipal AuthUser user) {
        return reminderService.get(user.id());
    }

    @PutMapping("/reminders")
    public PrayerReminderService.ReminderSettings saveReminders(
            @RequestBody PrayerReminderService.ReminderSettingsRequest request,
            @AuthenticationPrincipal AuthUser user) {
        return reminderService.save(user.id(), request);
    }
}
