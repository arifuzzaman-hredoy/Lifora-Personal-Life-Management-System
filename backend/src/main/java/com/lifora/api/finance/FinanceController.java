package com.lifora.api.finance;

import com.lifora.api.finance.FinanceDtos.FinanceReport;
import com.lifora.api.finance.FinanceDtos.FinanceSummary;
import com.lifora.api.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/finance")
@RequiredArgsConstructor
public class FinanceController {
    private final FinanceSummaryService summaryService;

    @GetMapping("/summary")
    public FinanceSummary summary(@RequestParam(required = false) String month, @AuthenticationPrincipal AuthUser user) {
        return summaryService.summary(user.id(), month);
    }

    @GetMapping("/report")
    public FinanceReport report(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                @AuthenticationPrincipal AuthUser user) {
        return summaryService.report(user.id(), from, to);
    }
}
