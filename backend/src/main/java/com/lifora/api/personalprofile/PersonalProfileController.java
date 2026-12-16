package com.lifora.api.personalprofile;

import com.lifora.api.security.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/profile")
@RequiredArgsConstructor
public class PersonalProfileController {
    private final PersonalProfileService service;

    @GetMapping
    public PersonalProfile get(@AuthenticationPrincipal AuthUser user) {
        return service.getOrCreate(user.id());
    }

    @PutMapping
    public PersonalProfile update(@Valid @RequestBody PersonalProfile body, @AuthenticationPrincipal AuthUser user, HttpServletRequest http) {
        return service.update(user.id(), body, http);
    }
}
