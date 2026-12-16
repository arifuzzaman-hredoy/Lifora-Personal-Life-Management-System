package com.lifora.api.health;

import com.lifora.api.common.ApiException;
import com.lifora.api.health.HealthDtos.WaterSummary;
import com.lifora.api.security.AuthUser;
import com.lifora.api.user.PreferenceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@RestController
@RequestMapping("/api/v1/water")
@RequiredArgsConstructor
public class WaterController {
    private static final int WATER_GOAL_ML = 2000;
    private final WaterLogRepository repository;
    private final PreferenceService preferenceService;

    private LocalDate today(Long userId) {
        try {
            return LocalDate.now(ZoneId.of(preferenceService.getOrCreate(userId).getTimezone()));
        } catch (Exception e) {
            return LocalDate.now();
        }
    }

    @GetMapping
    public List<WaterLog> list(@AuthenticationPrincipal AuthUser user) {
        return repository.findByUserIdOrderByIdDesc(user.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WaterLog add(@Valid @RequestBody WaterLog body, @AuthenticationPrincipal AuthUser user) {
        body.setId(null);
        body.setUserId(user.id());
        if (body.getLogDate() == null) body.setLogDate(today(user.id()));
        return repository.save(body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        WaterLog log = repository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Water log not found"));
        repository.delete(log);
    }

    @GetMapping("/summary")
    public WaterSummary summary(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                @AuthenticationPrincipal AuthUser user) {
        LocalDate day = date != null ? date : today(user.id());
        List<WaterLog> entries = repository.findByUserIdAndLogDateOrderByIdDesc(user.id(), day);
        int total = entries.stream().mapToInt(WaterLog::getAmountMl).sum();
        return new WaterSummary(day, total, WATER_GOAL_ML, entries);
    }
}
