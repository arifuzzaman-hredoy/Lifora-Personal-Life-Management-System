package com.lifora.api.social;

import com.lifora.api.common.BaseOwnedController;
import com.lifora.api.security.AuthUser;
import com.lifora.api.user.PreferenceService;
import jakarta.validation.Validator;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/v1/social-commitments")
public class SocialCommitmentController extends BaseOwnedController<SocialCommitment> {
    private final PreferenceService preferenceService;

    public SocialCommitmentController(SocialCommitmentRepository repo, Validator validator, PreferenceService preferenceService) {
        super(repo, validator);
        this.preferenceService = preferenceService;
    }

    public record UpcomingSocial(SocialCommitment commitment, LocalDate nextDate, long daysUntil) {}

    @GetMapping("/upcoming")
    public List<UpcomingSocial> upcoming(@RequestParam(defaultValue = "60") int days, @AuthenticationPrincipal AuthUser user) {
        int window = Math.max(1, Math.min(366, days));
        ZoneId zone;
        try { zone = ZoneId.of(preferenceService.getOrCreate(user.id()).getTimezone()); } catch (Exception e) { zone = ZoneId.of("Asia/Dhaka"); }
        LocalDate today = LocalDate.now(zone);
        List<UpcomingSocial> list = new ArrayList<>();
        for (SocialCommitment c : service.list(user.id())) {
            if (c.getEventDate() == null || c.isCompleted()) continue;
            LocalDate next = c.getEventDate();
            if (c.isRecurringYearly()) {
                next = c.getEventDate().withYear(today.getYear());
                if (next.isBefore(today)) next = next.plusYears(1);
            }
            long until = ChronoUnit.DAYS.between(today, next);
            if (until >= 0 && until <= window) list.add(new UpcomingSocial(c, next, until));
        }
        list.sort(Comparator.comparing(UpcomingSocial::nextDate));
        return list;
    }
}
