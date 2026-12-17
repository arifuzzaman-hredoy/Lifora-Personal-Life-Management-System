package com.lifora.api.user;

import com.lifora.api.common.ApiException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PreferenceService {
    /** Request attribute used to reuse one preference row across every service involved in a request. */
    private static final String REQUEST_ATTRIBUTE = PreferenceService.class.getName() + ".preference";

    private final UserPreferenceRepository repository;
    private final Validator validator;

    public UserPreference getOrCreate(Long userId) {
        UserPreference cached = cached(userId);
        if (cached != null) return cached;
        UserPreference pref = repository.findByUserId(userId).stream().findFirst().orElseGet(() -> {
            UserPreference created = new UserPreference();
            created.setUserId(userId);
            created.setDashboardWidgets(UserPreference.defaultWidgets());
            return repository.save(created);
        });
        cache(pref);
        return pref;
    }

    /** Persists an already validated preference row (used by services that modify routing fields). */
    public UserPreference save(UserPreference pref) {
        UserPreference saved = repository.save(pref);
        cache(saved);
        return saved;
    }

    public UserPreference update(Long userId, UserPreference body) {        UserPreference existing = getOrCreate(userId);
        BeanUtils.copyProperties(body, existing, "id", "userId", "updatedAt");
        if (existing.getDashboardWidgets() == null || existing.getDashboardWidgets().isEmpty()) {
            existing.setDashboardWidgets(UserPreference.defaultWidgets());
        }
        Set<ConstraintViolation<UserPreference>> violations = validator.validate(existing);
        if (!violations.isEmpty()) {
            throw ApiException.badRequest(violations.stream()
                    .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                    .sorted().collect(Collectors.joining("; ")));
        }
        UserPreference saved = repository.save(existing);
        cache(saved);
        return saved;
    }

    private UserPreference cached(Long userId) {
        ServletRequestAttributes attrs = requestAttributes();
        if (attrs == null) return null;
        Object value = attrs.getRequest().getAttribute(REQUEST_ATTRIBUTE);
        return value instanceof UserPreference pref && userId.equals(pref.getUserId()) ? pref : null;
    }

    private void cache(UserPreference pref) {
        ServletRequestAttributes attrs = requestAttributes();
        if (attrs != null && pref != null) attrs.getRequest().setAttribute(REQUEST_ATTRIBUTE, pref);
    }

    private ServletRequestAttributes requestAttributes() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs ? attrs : null;
    }
}
