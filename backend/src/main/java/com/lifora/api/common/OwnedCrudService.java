package com.lifora.api.common;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.beans.BeanUtils;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Generic owner-scoped CRUD service. Every query and mutation is scoped to the authenticated user id.
 */
public class OwnedCrudService<T extends OwnedEntity> {
    private static final String[] IMMUTABLE_FIELDS = {"id", "userId", "createdAt", "updatedAt"};

    protected final OwnedRepository<T> repo;
    protected final Validator validator;

    public OwnedCrudService(OwnedRepository<T> repo, Validator validator) {
        this.repo = repo;
        this.validator = validator;
    }

    public List<T> list(Long userId) {
        return repo.findByUserId(userId).stream()
                .sorted(Comparator.comparing(OwnedEntity::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    public T get(Long id, Long userId) {
        return repo.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Record not found"));
    }

    public T create(T body, Long userId) {
        body.setId(null);
        body.setUserId(userId);
        validate(body);
        return repo.save(body);
    }

    public T update(Long id, T body, Long userId) {
        T existing = get(id, userId);
        BeanUtils.copyProperties(body, existing, IMMUTABLE_FIELDS);
        validate(existing);
        return repo.save(existing);
    }

    public void delete(Long id, Long userId) {
        T existing = get(id, userId);
        repo.delete(existing);
    }

    public T save(T entity, Long userId) {
        entity.setUserId(userId);
        validate(entity);
        return repo.save(entity);
    }

    protected void validate(T entity) {
        Set<ConstraintViolation<T>> violations = validator.validate(entity);
        if (!violations.isEmpty()) {
            String message = violations.stream()
                    .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; "));
            throw ApiException.badRequest(message);
        }
    }
}
