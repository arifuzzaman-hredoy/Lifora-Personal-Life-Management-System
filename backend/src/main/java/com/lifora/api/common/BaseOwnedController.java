package com.lifora.api.common;

import com.lifora.api.security.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Reusable owner-scoped CRUD endpoints. Subclasses add module-specific routes.
 */
public abstract class BaseOwnedController<T extends OwnedEntity> {
    protected final OwnedCrudService<T> service;

    protected BaseOwnedController(OwnedRepository<T> repo, Validator validator) {
        this.service = new OwnedCrudService<>(repo, validator);
    }

    protected BaseOwnedController(OwnedCrudService<T> service) {
        this.service = service;
    }

    @GetMapping
    public List<T> list(@AuthenticationPrincipal AuthUser user) {
        return service.list(user.id());
    }

    @GetMapping("/{id}")
    public T get(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return service.get(id, user.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public T create(@Valid @RequestBody T body, @AuthenticationPrincipal AuthUser user) {
        return service.create(body, user.id());
    }

    @PutMapping("/{id}")
    public T update(@PathVariable Long id, @Valid @RequestBody T body, @AuthenticationPrincipal AuthUser user) {
        return service.update(id, body, user.id());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        service.delete(id, user.id());
    }
}
