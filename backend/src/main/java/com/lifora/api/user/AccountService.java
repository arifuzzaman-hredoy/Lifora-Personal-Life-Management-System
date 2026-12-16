package com.lifora.api.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifora.api.audit.AuditLogRepository;
import com.lifora.api.audit.AuditService;
import com.lifora.api.common.ApiException;
import com.lifora.api.common.OwnedRepository;
import com.lifora.api.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AccountService {
    private final UserRepository userRepository;
    private final PreferenceService preferenceService;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final AuditLogRepository auditLogRepository;
    private final ApplicationContext context;
    private final ObjectMapper objectMapper;

    public Map<String, Object> exportData(Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> ApiException.notFound("User not found"));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exportedAt", Instant.now().toString());
        data.put("application", "LIFORA");
        data.put("version", "1.0.0");
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("id", user.getId());
        profile.put("email", user.getEmail());
        profile.put("fullName", user.getFullName());
        profile.put("createdAt", user.getCreatedAt());
        data.put("profile", profile);
        data.put("preferences", preferenceService.getOrCreate(userId));

        Map<String, OwnedRepository> repos = context.getBeansOfType(OwnedRepository.class);
        repos.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            String key = entry.getKey();
            data.put(key, entry.getValue().findByUserId(userId));
        });
        data.put("auditLog", auditLogRepository.findTop50ByUserIdOrderByIdDesc(userId));
        return data;
    }

    public byte[] exportJson(Long userId) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(exportData(userId));
        } catch (Exception e) {
            throw new IllegalStateException("Unable to generate export", e);
        }
    }

    @Transactional
    public void deleteAccount(Long userId, String password, String confirmation, HttpServletRequest http) {
        User user = userRepository.findById(userId).orElseThrow(() -> ApiException.notFound("User not found"));
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw ApiException.unauthorized("Password is incorrect");
        }
        if (!"DELETE".equals(confirmation.trim())) {
            throw ApiException.badRequest("Type DELETE exactly to confirm account deletion");
        }
        auditService.log(userId, "ACCOUNT_DELETE", "USER", String.valueOf(userId), http, "Account and all personal records deleted");
        userRepository.delete(user);
        userRepository.flush();
    }
}
