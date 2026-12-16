package com.lifora.api.user;

import com.lifora.api.audit.AuditService;
import com.lifora.api.config.LiforaProperties;
import com.lifora.api.security.AuthUser;
import com.lifora.api.security.JwtAuthFilter;
import com.lifora.api.security.JwtService;
import com.lifora.api.user.dto.AuthDtos.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final JwtService jwtService;
    private final LiforaProperties properties;
    private final AuditService auditService;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http, HttpServletResponse response) {
        AuthService.AuthResult result = authService.register(request, isDesktop(http), http);
        setSessionCookie(response, result.token());
        return ResponseEntity.status(201).body(result.response());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http, HttpServletResponse response) {
        AuthService.AuthResult result = authService.login(request, isDesktop(http), http);
        setSessionCookie(response, result.token());
        return ResponseEntity.ok(result.response());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal AuthUser user, HttpServletRequest http, HttpServletResponse response) {
        if (user != null) auditService.log(user.id(), "LOGOUT", "USER", String.valueOf(user.id()), http, "Logout");
        ResponseCookie cookie = ResponseCookie.from(JwtAuthFilter.COOKIE_NAME, "")
                .httpOnly(true).secure(properties.isCookieSecure()).sameSite("Lax").path("/").maxAge(Duration.ZERO).build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return ResponseEntity.noContent().build();
    }

    private boolean isDesktop(HttpServletRequest request) {
        return "desktop".equalsIgnoreCase(request.getHeader("X-Lifora-Client"));
    }

    private void setSessionCookie(HttpServletResponse response, String token) {
        ResponseCookie cookie = ResponseCookie.from(JwtAuthFilter.COOKIE_NAME, token)
                .httpOnly(true)
                .secure(properties.isCookieSecure())
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ofSeconds(jwtService.getExpirationSeconds()))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
