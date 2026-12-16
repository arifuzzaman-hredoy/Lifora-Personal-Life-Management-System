package com.lifora.api.health;

import com.lifora.api.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/workouts")
@RequiredArgsConstructor
public class WorkoutController {
    private final WorkoutService service;

    @GetMapping
    public List<Workout> list(@AuthenticationPrincipal AuthUser user) {
        return service.list(user.id());
    }

    @GetMapping("/{id}")
    public Workout get(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return service.get(user.id(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Workout create(@Valid @RequestBody Workout body, @AuthenticationPrincipal AuthUser user) {
        return service.create(user.id(), body);
    }

    @PutMapping("/{id}")
    public Workout update(@PathVariable Long id, @Valid @RequestBody Workout body, @AuthenticationPrincipal AuthUser user) {
        return service.update(user.id(), id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        service.delete(user.id(), id);
    }
}
