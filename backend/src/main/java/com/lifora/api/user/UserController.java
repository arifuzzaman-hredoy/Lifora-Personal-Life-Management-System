package com.lifora.api.user;

import com.lifora.api.audit.AuditLog;
import com.lifora.api.audit.AuditLogRepository;
import com.lifora.api.audit.AuditService;
import com.lifora.api.common.ApiException;
import com.lifora.api.config.LiforaProperties;
import com.lifora.api.security.AuthUser;
import com.lifora.api.security.JwtAuthFilter;
import com.lifora.api.user.dto.AuthDtos.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class UserController {
    private final UserRepository userRepository;
    private final PreferenceService preferenceService;
    private final AccountService accountService;
    private final AuditLogRepository auditLogRepository;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;
    private final LiforaProperties properties;

    @GetMapping("/me")
    public MeResponse me(@AuthenticationPrincipal AuthUser auth) {
        User user = require(auth);
        return new MeResponse(UserView.from(user), preferenceService.getOrCreate(auth.id()));
    }

    @PutMapping("/me")
    public MeResponse updateProfile(@Valid @RequestBody UpdateProfileRequest request, @AuthenticationPrincipal AuthUser auth) {
        User user = require(auth);
        user.setFullName(request.fullName().trim());
        user = userRepository.save(user);
        return new MeResponse(UserView.from(user), preferenceService.getOrCreate(auth.id()));
    }

    @GetMapping("/me/preferences")
    public UserPreference getPreferences(@AuthenticationPrincipal AuthUser auth) {
        return preferenceService.getOrCreate(auth.id());
    }

    @PutMapping("/me/preferences")
    public UserPreference updatePreferences(@Valid @RequestBody UserPreference body, @AuthenticationPrincipal AuthUser auth) {
        return preferenceService.update(auth.id(), body);
    }

    @PostMapping("/me/password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request, @AuthenticationPrincipal AuthUser auth, HttpServletRequest http) {
        User user = require(auth);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw ApiException.unauthorized("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        auditService.log(auth.id(), "PASSWORD_CHANGE", "USER", String.valueOf(auth.id()), http, "Password changed");
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me/audit")
    public List<AuditLog> audit(@AuthenticationPrincipal AuthUser auth) {
        return auditLogRepository.findTop50ByUserIdOrderByIdDesc(auth.id());
    }

    @GetMapping("/account/export")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal AuthUser auth) {
        byte[] data = accountService.exportJson(auth.id());
        String filename = "lifora-export-" + Instant.now().toString().substring(0, 10) + ".json";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_JSON)
                .body(data);
    }

    @DeleteMapping("/account")
    public ResponseEntity<Void> deleteAccount(@Valid @RequestBody DeleteAccountRequest request, @AuthenticationPrincipal AuthUser auth, HttpServletRequest http, HttpServletResponse response) {
        accountService.deleteAccount(auth.id(), request.password(), request.confirmation(), http);
        ResponseCookie cookie = ResponseCookie.from(JwtAuthFilter.COOKIE_NAME, "")
                .httpOnly(true).secure(properties.isCookieSecure()).sameSite("Lax").path("/").maxAge(Duration.ZERO).build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return ResponseEntity.noContent().build();
    }

    private User require(AuthUser auth) {
        return userRepository.findById(auth.id()).orElseThrow(() -> ApiException.unauthorized("Account no longer exists"));
    }
}
