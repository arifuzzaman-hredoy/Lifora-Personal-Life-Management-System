package com.lifora.api.ai.provider;

import com.lifora.api.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiProviderController {
    private final AiProviderService providerService;
    private final AiDiagnosticsService diagnosticsService;

    @GetMapping("/providers")
    public Map<String, Object> overview(@AuthenticationPrincipal AuthUser user) {
        return providerService.overview(user.id());
    }

    @PostMapping("/providers/{providerId}")
    public Map<String, Object> create(@PathVariable String providerId,
                                      @RequestBody AiProviderService.SaveProviderRequest request,
                                      @AuthenticationPrincipal AuthUser user) {
        return providerService.create(user.id(), providerId, request);
    }

    @PutMapping("/providers/config/{id}")
    public Map<String, Object> update(@PathVariable Long id,
                                      @RequestBody AiProviderService.SaveProviderRequest request,
                                      @AuthenticationPrincipal AuthUser user) {
        return providerService.update(user.id(), id, request);
    }

    @DeleteMapping("/providers/config/{id}")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        providerService.delete(user.id(), id);
    }

    @PostMapping("/providers/config/{id}/test")
    public Map<String, Object> test(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return providerService.test(user.id(), id);
    }

    @PostMapping("/providers/config/{id}/refresh-models")
    public Map<String, Object> refreshModels(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return providerService.refreshModels(user.id(), id);
    }

    @PostMapping("/providers/config/{id}/reset")
    public Map<String, Object> reset(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return providerService.reset(user.id(), id);
    }

    @GetMapping("/models")
    public List<Map<String, Object>> models(@RequestParam(required = false) String provider,
                                           @RequestParam(defaultValue = "false") boolean freeOnly,
                                           @RequestParam(required = false) String search,
                                           @AuthenticationPrincipal AuthUser user) {
        return providerService.models(user.id(), provider, freeOnly, search);
    }

    @PostMapping("/models/activate")
    public Map<String, Object> activate(@Valid @RequestBody AiProviderService.ActivateModelRequest request,
                                        @AuthenticationPrincipal AuthUser user) {
        return providerService.activate(user.id(), request);
    }

    @GetMapping("/failover")
    public Map<String, Object> failover(@AuthenticationPrincipal AuthUser user) {
        return providerService.failover(user.id());
    }

    @GetMapping("/runtime")
    public Map<String, Object> runtime(@AuthenticationPrincipal AuthUser user) {
        return diagnosticsService.diagnostics(user.id());
    }

    @PutMapping("/failover/settings")
    public Map<String, Object> updateSettings(@RequestBody AiProviderService.SettingsRequest request,
                                              @AuthenticationPrincipal AuthUser user) {
        return providerService.updateSettings(user.id(), request);
    }
}
