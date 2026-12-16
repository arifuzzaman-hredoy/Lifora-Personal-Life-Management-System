package com.lifora.api.ai;

import com.lifora.api.security.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiController {
    private final AiService aiService;
    private final AiToolService aiToolService;

    public record CreateConversationRequest(@Size(max = 180) String title) {}
    public record RenameRequest(@NotBlank @Size(max = 180) String title) {}
    public record MessageRequest(@NotBlank @Size(max = 4000) String content) {}
    public record ChatRequest(@NotBlank @Size(max = 4000) String content, Long conversationId) {}

    @GetMapping("/status")
    public Map<String, Object> status(@AuthenticationPrincipal AuthUser user) {
        return aiService.status(user.id());
    }

    @GetMapping("/conversations")
    public List<Map<String, Object>> conversations(@AuthenticationPrincipal AuthUser user) {
        return aiService.conversations(user.id());
    }

    @PostMapping("/conversations")
    @ResponseStatus(HttpStatus.CREATED)
    public AiConversation create(@RequestBody(required = false) CreateConversationRequest request, @AuthenticationPrincipal AuthUser user) {
        return aiService.createConversation(user.id(), request == null ? null : request.title());
    }

    @GetMapping("/conversations/{id}")
    public Map<String, Object> get(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return aiService.conversation(user.id(), id);
    }

    @PatchMapping("/conversations/{id}")
    public AiConversation rename(@PathVariable Long id, @Valid @RequestBody RenameRequest request, @AuthenticationPrincipal AuthUser user) {
        return aiService.renameConversation(user.id(), id, request.title());
    }

    @DeleteMapping("/conversations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        aiService.deleteConversation(user.id(), id);
    }

    @PostMapping("/conversations/{id}/messages")
    public AiService.ChatResult send(@PathVariable Long id, @Valid @RequestBody MessageRequest request, @AuthenticationPrincipal AuthUser user) {
        return aiService.chat(user.id(), id, request.content());
    }

    @PostMapping("/chat")
    public AiService.ChatResult chat(@Valid @RequestBody ChatRequest request, @AuthenticationPrincipal AuthUser user) {
        return aiService.chat(user.id(), request.conversationId(), request.content());
    }

    @GetMapping("/actions")
    public List<AiPendingAction> actions(@RequestParam(defaultValue = "PENDING") String status, @AuthenticationPrincipal AuthUser user) {
        return aiToolService.list(user.id(), status);
    }

    @PostMapping("/actions/{id}/confirm")
    public AiPendingAction confirmAction(@PathVariable Long id, @AuthenticationPrincipal AuthUser user, HttpServletRequest http) {
        return aiToolService.confirm(user.id(), id, http);
    }

    @PostMapping("/actions/{id}/cancel")
    public AiPendingAction cancelAction(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return aiToolService.cancel(user.id(), id);
    }
}
