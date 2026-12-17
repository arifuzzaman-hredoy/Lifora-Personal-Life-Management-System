package com.lifora.api.integration;

import com.lifora.api.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/integrations")
@RequiredArgsConstructor
public class IntegrationController {
    private final IntegrationService service;

    @GetMapping
    public Map<String, Object> overview(@AuthenticationPrincipal AuthUser user) {
        return service.overview(user.id());
    }

    @PutMapping("/gmail")
    public Map<String, Object> saveGmail(@RequestBody IntegrationService.GmailRequest request, @AuthenticationPrincipal AuthUser user) {
        return service.saveGmail(user.id(), request);
    }

    @DeleteMapping("/gmail")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disconnectGmail(@AuthenticationPrincipal AuthUser user) {
        service.disconnect(user.id(), IntegrationService.GMAIL);
    }

    @PostMapping("/gmail/test")
    public Map<String, Object> testGmail(@AuthenticationPrincipal AuthUser user) {
        return service.testGmail(user.id());
    }

    @PostMapping("/gmail/test-email")
    public Map<String, Object> sendTestEmail(@AuthenticationPrincipal AuthUser user) {
        return service.sendTestEmail(user.id());
    }

    @PutMapping("/telegram")
    public Map<String, Object> saveTelegram(@RequestBody IntegrationService.TelegramRequest request, @AuthenticationPrincipal AuthUser user) {
        return service.saveTelegram(user.id(), request);
    }

    @DeleteMapping("/telegram")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disconnectTelegram(@AuthenticationPrincipal AuthUser user) {
        service.disconnect(user.id(), IntegrationService.TELEGRAM);
    }

    @PostMapping("/telegram/test")
    public Map<String, Object> testTelegram(@AuthenticationPrincipal AuthUser user) {
        return service.testTelegram(user.id());
    }

    @PostMapping("/telegram/test-message")
    public Map<String, Object> sendTestTelegram(@AuthenticationPrincipal AuthUser user) {
        return service.sendTestTelegram(user.id());
    }
}
