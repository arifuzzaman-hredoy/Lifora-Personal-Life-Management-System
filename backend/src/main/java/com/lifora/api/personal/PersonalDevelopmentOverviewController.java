package com.lifora.api.personal;

import com.lifora.api.goal.GoalRepository;
import com.lifora.api.security.AuthUser;
import com.lifora.api.user.PreferenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/personal-development")
@RequiredArgsConstructor
public class PersonalDevelopmentOverviewController {
    private final JournalEntryRepository journalRepository;
    private final SelfAssessmentRepository assessmentRepository;
    private final AchievementRepository achievementRepository;
    private final GoalRepository goalRepository;
    private final PreferenceService preferenceService;

    public record PersonalDevelopmentOverview(int journalTotal, int journalLast30Days, Double avgMood30d, Double avgEnergy30d,
                                              SelfAssessment latestAssessment, Map<String, Double> avgScores,
                                              int achievementsCount, int activeGoals) {}

    @GetMapping("/overview")
    public PersonalDevelopmentOverview overview(@AuthenticationPrincipal AuthUser user) {
        ZoneId zone;
        try { zone = ZoneId.of(preferenceService.getOrCreate(user.id()).getTimezone()); } catch (Exception e) { zone = ZoneId.of("Asia/Dhaka"); }
        LocalDate today = LocalDate.now(zone);
        List<JournalEntry> entries = journalRepository.findByUserId(user.id());
        List<JournalEntry> recent = entries.stream().filter(e -> e.getEntryDate() != null && !e.getEntryDate().isBefore(today.minusDays(29)) && !e.getEntryDate().isAfter(today)).toList();
        Double avgMood = recent.isEmpty() ? null : Math.round(recent.stream().mapToInt(JournalEntry::getMood).average().orElse(0) * 10.0) / 10.0;
        Double avgEnergy = recent.isEmpty() ? null : Math.round(recent.stream().mapToInt(JournalEntry::getEnergy).average().orElse(0) * 10.0) / 10.0;

        List<SelfAssessment> assessments = assessmentRepository.findByUserId(user.id());
        SelfAssessment latest = assessments.stream().filter(a -> a.getAssessmentDate() != null)
                .max(java.util.Comparator.comparing(SelfAssessment::getAssessmentDate).thenComparing(SelfAssessment::getId)).orElse(null);
        Map<String, Double> avgScores = new LinkedHashMap<>();
        if (latest != null) {
            List<SelfAssessment> lastFive = assessments.stream().filter(a -> a.getAssessmentDate() != null && !a.getAssessmentDate().isAfter(today))
                    .sorted(java.util.Comparator.comparing(SelfAssessment::getAssessmentDate).reversed()).limit(5).toList();
            avgScores.put("discipline", round(lastFive.stream().mapToInt(SelfAssessment::getDiscipline).average().orElse(0)));
            avgScores.put("confidence", round(lastFive.stream().mapToInt(SelfAssessment::getConfidence).average().orElse(0)));
            avgScores.put("emotionalControl", round(lastFive.stream().mapToInt(SelfAssessment::getEmotionalControl).average().orElse(0)));
            avgScores.put("communication", round(lastFive.stream().mapToInt(SelfAssessment::getCommunication).average().orElse(0)));
            avgScores.put("responsibility", round(lastFive.stream().mapToInt(SelfAssessment::getResponsibility).average().orElse(0)));
        }
        return new PersonalDevelopmentOverview(entries.size(), recent.size(), avgMood, avgEnergy, latest, avgScores,
                achievementRepository.findByUserId(user.id()).size(),
                (int) goalRepository.findByUserId(user.id()).stream().filter(g -> "ACTIVE".equals(g.getStatus())).count());
    }

    private double round(double v) { return Math.round(v * 10.0) / 10.0; }
}
