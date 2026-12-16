package com.lifora.api.user;

import com.lifora.api.common.ApiException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PreferenceService {
    private final UserPreferenceRepository repository;
    private final Validator validator;

    public UserPreference getOrCreate(Long userId) {
        return repository.findByUserId(userId).stream().findFirst().orElseGet(() -> {
            UserPreference pref = new UserPreference();
            pref.setUserId(userId);
            pref.setDashboardWidgets(UserPreference.defaultWidgets());
            return repository.save(pref);
        });
    }

    public UserPreference update(Long userId, UserPreference body) {
        UserPreference existing = getOrCreate(userId);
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
        return repository.save(existing);
    }
}
