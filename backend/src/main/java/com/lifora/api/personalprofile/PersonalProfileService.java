package com.lifora.api.personalprofile;

import com.lifora.api.audit.AuditService;
import com.lifora.api.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PersonalProfileService {
    private static final String[] IMMUTABLE_FIELDS = {"id", "userId", "createdAt", "updatedAt"};

    private final PersonalProfileRepository repository;
    private final Validator validator;
    private final AuditService auditService;

    @Transactional
    public PersonalProfile getOrCreate(Long userId) {
        return repository.findByUserId(userId).stream().findFirst().orElseGet(() -> {
            PersonalProfile profile = new PersonalProfile();
            profile.setUserId(userId);
            profile.setCountry("Bangladesh");
            profile.setNationality("Bangladeshi");
            profile.setPrayerCity("Rangpur");
            profile.setPrayerCountry("Bangladesh");
            profile.setWakeBeforeFajrMinutes(30);
            return repository.save(profile);
        });
    }

    @Transactional
    public PersonalProfile update(Long userId, PersonalProfile body, HttpServletRequest http) {
        PersonalProfile existing = getOrCreate(userId);
        BeanUtils.copyProperties(body, existing, IMMUTABLE_FIELDS);
        Set<ConstraintViolation<PersonalProfile>> violations = validator.validate(existing);
        if (!violations.isEmpty()) {
            String message = violations.stream()
                    .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; "));
            throw ApiException.badRequest(message);
        }
        PersonalProfile saved = repository.save(existing);
        auditService.log(userId, "PROFILE_UPDATE", "PERSONAL_PROFILE", String.valueOf(saved.getId()), http, "Central personal profile updated");
        return saved;
    }
}
