package com.lifora.api.care;

import com.lifora.api.care.PersonalCareDtos.CareLogRequest;
import com.lifora.api.care.PersonalCareDtos.TodayCare;
import com.lifora.api.common.ApiException;
import com.lifora.api.common.BaseOwnedController;
import com.lifora.api.routine.RoutineService;
import com.lifora.api.security.AuthUser;
import com.lifora.api.user.PreferenceService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/personal-care")
public class PersonalCareController extends BaseOwnedController<PersonalCareTask> {
    private final PersonalCareTaskRepository taskRepository;
    private final PersonalCareLogRepository logRepository;
    private final PreferenceService preferenceService;

    public PersonalCareController(PersonalCareTaskRepository repo, Validator validator, PersonalCareLogRepository logRepository, PreferenceService preferenceService) {
        super(repo, validator);
        this.taskRepository = repo;
        this.logRepository = logRepository;
        this.preferenceService = preferenceService;
    }

    private ZoneId zone(Long userId) {
        try {
            return ZoneId.of(preferenceService.getOrCreate(userId).getTimezone());
        } catch (Exception e) {
            return ZoneId.of("Asia/Dhaka");
        }
    }

    @GetMapping("/today")
    public List<TodayCare> today(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                 @AuthenticationPrincipal AuthUser user) {
        LocalDate day = date != null ? date : LocalDate.now(zone(user.id()));
        Map<Long, PersonalCareLog> logs = logRepository.findByUserIdAndLogDate(user.id(), day).stream()
                .collect(Collectors.toMap(PersonalCareLog::getTaskId, l -> l, (a, b) -> a));
        int dow = day.getDayOfWeek().getValue();
        List<TodayCare> result = new ArrayList<>();
        for (PersonalCareTask t : taskRepository.findByUserId(user.id())) {
            if (!t.isActive()) continue;
            String freq = t.getFrequency() == null ? "DAILY" : t.getFrequency();
            boolean due = !"WEEKLY".equals(freq) || RoutineService.hasDay(t.getDaysOfWeek(), dow);
            if (!due) continue;
            PersonalCareLog log = logs.get(t.getId());
            boolean completed = log != null && log.isCompleted();
            result.add(new TodayCare(t, completed, log != null ? log.getCompletedAt() : null));
        }
        result.sort((a, b) -> {
            var ta = a.task().getPreferredTime();
            var tb = b.task().getPreferredTime();
            if (ta == null && tb == null) return 0;
            if (ta == null) return 1;
            if (tb == null) return -1;
            return ta.compareTo(tb);
        });
        return result;
    }

    @PostMapping("/{id}/log")
    @Transactional
    public TodayCare log(@PathVariable Long id, @RequestBody CareLogRequest request, @AuthenticationPrincipal AuthUser user) {
        PersonalCareTask task = taskRepository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Personal care task not found"));
        LocalDate day = request.date() != null ? request.date() : LocalDate.now(zone(user.id()));
        boolean target = request.completed() == null || request.completed();
        PersonalCareLog log = logRepository.findByTaskIdAndLogDate(id, day).orElse(null);
        if (log == null) {
            log = new PersonalCareLog();
            log.setUserId(user.id());
            log.setTaskId(id);
            log.setLogDate(day);
        }
        log.setCompleted(target);
        log.setCompletedAt(target ? Instant.now() : null);
        log = logRepository.save(log);
        return new TodayCare(task, log.isCompleted(), log.getCompletedAt());
    }
}
