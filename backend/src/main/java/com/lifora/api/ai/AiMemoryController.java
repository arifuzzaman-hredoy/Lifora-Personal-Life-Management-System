package com.lifora.api.ai;

import com.lifora.api.common.ApiException;
import com.lifora.api.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Owner-scoped CRUD and retrieval for assistant memories.
 *
 * Retrieval supports exact lookup, semantic (token overlap) lookup, category and source filters
 * and time ranges. Creating a memory that already exists (case and whitespace insensitive)
 * merges into the existing row instead of duplicating it; nothing is ever deleted implicitly.
 */
@RestController
@RequestMapping("/api/v1/ai/memories")
@RequiredArgsConstructor
public class AiMemoryController {
    private final AiMemoryRepository repository;

    @GetMapping
    public List<AiMemory> list(@AuthenticationPrincipal AuthUser user,
                              @RequestParam(required = false) String q,
                              @RequestParam(required = false) String category,
                              @RequestParam(required = false) String source,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                              @RequestParam(defaultValue = "100") int limit) {
        List<AiMemory> memories = repository.findByUserIdAndConfirmedTrueOrderByImportanceDescUpdatedAtDesc(user.id());
        if (q != null && !q.isBlank()) memories = search(memories, q.trim());
        if (category != null && !category.isBlank()) memories = memories.stream().filter(m -> category.equalsIgnoreCase(m.getCategory())).toList();
        if (source != null && !source.isBlank()) memories = memories.stream().filter(m -> source.equalsIgnoreCase(m.getSource())).toList();
        if (from != null) memories = memories.stream().filter(m -> m.getUpdatedAt() != null && !m.getUpdatedAt().atZone(ZoneId.systemDefault()).toLocalDate().isBefore(from)).toList();
        if (to != null) memories = memories.stream().filter(m -> m.getUpdatedAt() != null && !m.getUpdatedAt().atZone(ZoneId.systemDefault()).toLocalDate().isAfter(to)).toList();
        return memories.stream().limit(Math.min(100, Math.max(1, limit))).toList();
    }

    /** Exact content match first, then token-overlap ranking (no synonyms are invented). */
    static List<AiMemory> search(List<AiMemory> memories, String query) {
        List<AiMemory> exact = memories.stream().filter(m -> m.getContent() != null && m.getContent().equalsIgnoreCase(query)).toList();
        if (!exact.isEmpty()) return exact;
        Set<String> tokens = tokens(query);
        if (tokens.isEmpty()) return List.of();
        return memories.stream()
                .map(m -> Map.entry(m, overlap(m.getContent(), tokens)))
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<AiMemory, Long>comparingByValue().reversed())
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    private static Set<String> tokens(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(w -> w.length() > 1).collect(Collectors.toSet());
    }

    private static long overlap(String content, Set<String> tokens) {
        if (content == null) return 0;
        String lower = content.toLowerCase(Locale.ROOT);
        return tokens.stream().filter(lower::contains).count();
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
            existing.setLastConfirmedAt(Instant.now());
            return repository.save(existing);
        }
        // A memory submitted by its owner is an explicit confirmation event; nothing else is inferred.
        body.setLastConfirmedAt(Instant.now());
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
        if (body.isConfirmed()) existing.setLastConfirmedAt(Instant.now());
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
