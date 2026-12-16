package com.lifora.api.prayer;

import com.lifora.api.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/prayer-times")
@RequiredArgsConstructor
public class PrayerTimesController {
    private final PrayerTimesService service;

    @GetMapping
    public PrayerTimesService.PrayerDay day(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @AuthenticationPrincipal AuthUser user) {
        return service.day(user.id(), date);
    }
}
