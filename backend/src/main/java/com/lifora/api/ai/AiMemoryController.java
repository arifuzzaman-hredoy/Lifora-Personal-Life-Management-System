package com.lifora.api.ai;

import com.lifora.api.common.ApiException;
import com.lifora.api.security.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Owner-scoped CRUD for assistant memories. Creating a memory that already exists (case and
 * whitespace insensitive) merges into the existing row instead of duplicating it.
 */
@RestController
@RequestMapping("/api/v1/ai/memories")
@RequiredArgsConstructor
public class AiMemoryController {
    private final AiMemoryRepository repository;
    private final Validator validator;

    @GetMapping
    public List<AiMemory> list(@AuthenticationPrincipal AuthUser user) {
        return repository.findByUserIdAndConfirmedTrueOrderByImportanceDescUpdatedAtDesc(user.id());
    }

    @GetMapping("/{id}")
    public AiMemory get(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return owned(id, user);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AiMemory create(@Valid @RequestBody AiMemory body, @AuthenticationPrincipal AuthUser user) {
        body.setId(null);
        body.setUserId(user.id());
        body.setContent(normalize(body.getContent()));
        if (body.getContent() == null || body.getContent().isBlank()) throw ApiException.badRequest("Memory content is required");
        AiMemory existing = repository.findFirstByUserIdAndContentIgnoreCase(user.id(), body.getContent()).orElse(null);
        if (existing != null) {
            existing.setConfirmed(true);
            if (body.getCategory() != null && !body.getCategory().isBlank()) existing.setCategory(body.getCategory());
            existing.setImportance(Math.max(existing.getImportance(), body.getImportance()));
            if (body.getSource() != null && !body.getSource().isBlank()) existing.setSource(body.getSource());
            return repository.save(existing);
        }
        return repository.save(body);
    }

    @PutMapping("/{id}")
    public AiMemory update(@PathVariable Long id, @Valid @RequestBody AiMemory body, @AuthenticationPrincipal AuthUser user) {
        AiMemory existing = owned(id, user);
        existing.setContent(normalize(body.getContent()));
        existing.setCategory(body.getCategory());
        existing.setImportance(body.getImportance());
        if (body.getSource() != null) existing.setSource(body.getSource());
        existing.setConfirmed(body.isConfirmed());
        return repository.save(existing);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        repository.delete(owned(id, user));
    }

    private AiMemory owned(Long id, AuthUser user) {
        return repository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Memory not found"));
    }

    static String normalize(String content) {
        return content == null ? null : content.replaceAll("\\s+", " ").trim();
    }
}
