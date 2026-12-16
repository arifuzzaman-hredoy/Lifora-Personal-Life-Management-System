package com.lifora.api.user;

import com.lifora.api.audit.AuditService;
import com.lifora.api.common.ApiException;
import com.lifora.api.config.LiforaProperties;
import com.lifora.api.security.JwtService;
import com.lifora.api.user.dto.AuthDtos.*;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepository;
    private final PreferenceService preferenceService;
    private final OnboardingService onboardingService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LiforaProperties properties;
    private final AuditService auditService;

    public record AuthResult(String token, AuthResponse response) {}

    @Transactional
    public AuthResult register(RegisterRequest request, boolean desktop, HttpServletRequest http) {
        if (!properties.isRegistrationEnabled()) {
            throw ApiException.forbidden("Registration is disabled on this instance");
        }
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("An account with this email already exists");
        }
        User user = new User();
        user.setEmail(email);
        user.setFullName(request.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole("USER");
        user.setEnabled(true);
        user = userRepository.save(user);

        UserPreference pref = preferenceService.getOrCreate(user.getId());
        onboardingService.seedDefaults(user.getId(), pref.getTimezone());

        auditService.log(user.getId(), "REGISTER", "USER", String.valueOf(user.getId()), http, "Account created");
        String token = jwtService.generateToken(user);
        return new AuthResult(token, new AuthResponse(desktop ? token : null, UserView.from(user), pref));
    }

    public AuthResult login(LoginRequest request, boolean desktop, HttpServletRequest http) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("Invalid email or password");
        }
        if (!user.isEnabled()) {
            throw ApiException.forbidden("This account is disabled");
        }
        UserPreference pref = preferenceService.getOrCreate(user.getId());
        auditService.log(user.getId(), "LOGIN", "USER", String.valueOf(user.getId()), http, "Password login");
        String token = jwtService.generateToken(user);
        return new AuthResult(token, new AuthResponse(desktop ? token : null, UserView.from(user), pref));
    }

    public User requireUser(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> ApiException.unauthorized("Account no longer exists"));
    }
}
