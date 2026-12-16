package com.lifora.api.audit;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditLogRepository repository;

    public void log(Long userId, String action, String entityType, String entityId, HttpServletRequest request, String details) {
        try {
            AuditLog log = new AuditLog();
            log.setUserId(userId);
            log.setAction(action);
            log.setEntityType(entityType);
            log.setEntityId(entityId);
            if (request != null) {
                log.setIpAddress(clientIp(request));
                String ua = request.getHeader("User-Agent");
                log.setUserAgent(ua != null && ua.length() > 290 ? ua.substring(0, 290) : ua);
            }
            log.setDetails(details != null && details.length() > 590 ? details.substring(0, 590) : details);
            repository.save(log);
        } catch (Exception e) {
            // Audit logging must never break the primary operation.
            log.warn("Audit log write failed for action {}: {}", action, e.getClass().getSimpleName());
        }
    }

    public void log(Long userId, String action, String entityType, String entityId, String details) {
        log(userId, action, entityType, entityId, null, details);
    }

    public static String clientIp(HttpServletRequest request) {
        if (request == null) return null;
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
