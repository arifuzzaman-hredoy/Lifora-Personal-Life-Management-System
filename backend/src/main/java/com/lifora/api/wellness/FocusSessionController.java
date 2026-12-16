package com.lifora.api.wellness;

import com.lifora.api.common.ApiException;
import com.lifora.api.security.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/focus-sessions")
@RequiredArgsConstructor
public class FocusSessionController {
    private final FocusSessionRepository repository;

    public record StartRequest(@NotBlank @Size(max = 160) String title, @Size(max = 40) String category,
                               @NotNull @Min(1) @Max(240) Integer plannedMinutes) {}
    public record CompleteRequest(Integer actualMinutes, String notes) {}

    @GetMapping
    public List<FocusSession> list(@AuthenticationPrincipal AuthUser user) {
        return repository.findByUserIdOrderByIdDesc(user.id());
    }

    @GetMapping("/{id}")
    public FocusSession get(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return repository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Focus session not found"));
    }

    @PostMapping("/start")
    @ResponseStatus(HttpStatus.CREATED)
    public FocusSession start(@Valid @RequestBody StartRequest request, @AuthenticationPrincipal AuthUser user) {
        List<FocusSession> active = repository.findByUserIdOrderByIdDesc(user.id()).stream().filter(s -> "ACTIVE".equals(s.getStatus())).toList();
        if (!active.isEmpty()) throw ApiException.conflict("You already have an active focus session. Complete or cancel it first.");
        FocusSession s = new FocusSession();
        s.setUserId(user.id());
        s.setTitle(request.title().trim());
        s.setCategory(request.category());
        s.setStartAt(Instant.now());
        s.setPlannedMinutes(request.plannedMinutes());
        s.setStatus("ACTIVE");
        return repository.save(s);
    }

    @PostMapping("/{id}/distraction")
    public FocusSession distraction(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        FocusSession s = repository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Focus session not found"));
        if (!"ACTIVE".equals(s.getStatus())) throw ApiException.badRequest("Only active focus sessions can record distractions");
        s.setDistractionCount(s.getDistractionCount() + 1);
        return repository.save(s);
    }

    @PostMapping("/{id}/complete")
    public FocusSession complete(@PathVariable Long id, @RequestBody(required = false) CompleteRequest request, @AuthenticationPrincipal AuthUser user) {
        FocusSession s = repository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Focus session not found"));
        if (!"ACTIVE".equals(s.getStatus())) throw ApiException.badRequest("Focus session is not active");
        long elapsed = Duration.between(s.getStartAt(), Instant.now()).toMinutes();
        int actual = request != null && request.actualMinutes() != null ? request.actualMinutes() : (int) Math.max(1, elapsed);
        s.setActualMinutes(Math.max(0, Math.min(actual, 480)));
        if (request != null && request.notes() != null) s.setNotes(request.notes().length() > 400 ? request.notes().substring(0, 400) : request.notes());
        s.setStatus("COMPLETED");
        return repository.save(s);
    }

    @PostMapping("/{id}/cancel")
    public FocusSession cancel(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        FocusSession s = repository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Focus session not found"));
        if (!"ACTIVE".equals(s.getStatus())) throw ApiException.badRequest("Focus session is not active");
        long elapsed = Duration.between(s.getStartAt(), Instant.now()).toMinutes();
        s.setActualMinutes((int) Math.max(0, Math.min(elapsed, 480)));
        s.setStatus("CANCELLED");
        return repository.save(s);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        FocusSession s = repository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Focus session not found"));
        repository.delete(s);
    }
}
