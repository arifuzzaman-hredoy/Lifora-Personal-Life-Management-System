package com.lifora.api.habit;

import com.lifora.api.common.BaseOwnedController;
import com.lifora.api.habit.HabitDtos.HabitOverview;
import com.lifora.api.habit.HabitDtos.ToggleResult;
import com.lifora.api.security.AuthUser;
import jakarta.validation.Validator;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/habits")
public class HabitController extends BaseOwnedController<Habit> {
    private final HabitService habitService;

    public HabitController(HabitRepository repo, Validator validator, HabitService habitService) {
        super(repo, validator);
        this.habitService = habitService;
    }

    @PostMapping("/{id}/toggle")
    public ToggleResult toggle(@PathVariable Long id,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                               @RequestParam(required = false) String note,
                               @AuthenticationPrincipal AuthUser user) {
        return habitService.toggle(user.id(), id, date, note);
    }

    @GetMapping("/overview")
    public List<HabitOverview> overview(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                        @AuthenticationPrincipal AuthUser user) {
        return habitService.overview(user.id(), from, to);
    }
}
