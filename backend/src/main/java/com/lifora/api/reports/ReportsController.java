package com.lifora.api.reports;

import com.lifora.api.reports.ReportsService.Report;
import com.lifora.api.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportsController {
    private final ReportsService reportsService;

    @GetMapping("/daily")
    public Report daily(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                        @AuthenticationPrincipal AuthUser user) {
        return reportsService.daily(user.id(), date);
    }

    @GetMapping("/weekly")
    public Report weekly(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
                         @AuthenticationPrincipal AuthUser user) {
        return reportsService.weekly(user.id(), end);
    }

    @GetMapping("/monthly")
    public Report monthly(@RequestParam(required = false) String month, @AuthenticationPrincipal AuthUser user) {
        return reportsService.monthly(user.id(), month);
    }

    @GetMapping("/range")
    public Report range(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                        @AuthenticationPrincipal AuthUser user) {
        return reportsService.range(user.id(), from, to);
    }

    @GetMapping("/overview")
    public Map<String, Object> overview(@AuthenticationPrincipal AuthUser user) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("daily", reportsService.daily(user.id(), null));
        out.put("weekly", reportsService.weekly(user.id(), null));
        out.put("monthly", reportsService.monthly(user.id(), null));
        out.put("generatedAt", java.time.Instant.now().toString());
        return out;
    }
}
