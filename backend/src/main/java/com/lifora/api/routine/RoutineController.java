package com.lifora.api.routine;

import com.lifora.api.common.BaseOwnedController;
import com.lifora.api.routine.RoutineDtos.*;
import com.lifora.api.security.AuthUser;
import jakarta.validation.Validator;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/routines")
public class RoutineController extends BaseOwnedController<Routine> {
    private final RoutineService routineService;

    public RoutineController(RoutineRepository repo, Validator validator, RoutineService routineService) {
        super(repo, validator);
        this.routineService = routineService;
    }

    @GetMapping("/today")
    public List<TodayItem> today(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                 @AuthenticationPrincipal AuthUser user) {
        return routineService.today(user.id(), date);
    }

    @GetMapping("/conflicts")
    public List<Conflict> conflicts(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                    @AuthenticationPrincipal AuthUser user) {
        return routineService.conflicts(user.id(), date);
    }

    @GetMapping("/suggest-reschedule")
    public RescheduleSuggestion suggest(@RequestParam Long activityId,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                        @AuthenticationPrincipal AuthUser user) {
        return routineService.suggestReschedule(user.id(), activityId, date);
    }

    @GetMapping("/history")
    public List<HistoryItem> history(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                     @AuthenticationPrincipal AuthUser user) {
        return routineService.history(user.id(), from, to);
    }
}
