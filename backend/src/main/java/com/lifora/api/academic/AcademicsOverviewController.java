package com.lifora.api.academic;

import com.lifora.api.academic.AcademicDtos.*;
import com.lifora.api.security.AuthUser;
import com.lifora.api.user.PreferenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/academics")
@RequiredArgsConstructor
public class AcademicsOverviewController {
    private final AcademicSubjectRepository subjectRepository;
    private final AcademicChapterRepository chapterRepository;
    private final AcademicExamRepository examRepository;
    private final AcademicAssignmentRepository assignmentRepository;
    private final StudySessionRepository sessionRepository;
    private final StudyPlanRepository planRepository;
    private final PreferenceService preferenceService;

    private LocalDate today(Long userId) {
        try {
            return LocalDate.now(ZoneId.of(preferenceService.getOrCreate(userId).getTimezone()));
        } catch (Exception e) {
            return LocalDate.now();
        }
    }

    @GetMapping("/overview")
    public AcademicsOverview overview(@AuthenticationPrincipal AuthUser user) {
        LocalDate today = today(user.id());
        List<AcademicSubject> subjects = subjectRepository.findByUserId(user.id());
        List<AcademicChapter> chapters = chapterRepository.findByUserId(user.id());
        Map<Long, String> subjectNames = subjects.stream().collect(Collectors.toMap(AcademicSubject::getId, AcademicSubject::getName));

        List<SubjectProgress> progresses = new ArrayList<>();
        for (AcademicSubject s : subjects) {
            List<AcademicChapter> own = chapters.stream().filter(c -> Objects.equals(c.getSubjectId(), s.getId())).toList();
            int total = own.size();
            int done = (int) own.stream().filter(c -> "COMPLETED".equals(c.getStatus())).count();
            int inProgress = (int) own.stream().filter(c -> "IN_PROGRESS".equals(c.getStatus())).count();
            BigDecimal est = own.stream().map(c -> c.getEstimatedHours() == null ? BigDecimal.ZERO : c.getEstimatedHours()).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal completedHours = own.stream().filter(c -> "COMPLETED".equals(c.getStatus()))
                    .map(c -> c.getEstimatedHours() == null ? BigDecimal.ZERO : c.getEstimatedHours()).reduce(BigDecimal.ZERO, BigDecimal::add);
            double pct = total == 0 ? 0 : Math.round((done * 1000.0) / total) / 10.0;
            progresses.add(new SubjectProgress(s, total, done, inProgress, est, completedHours, pct));
        }

        List<ExamCountdown> exams = examRepository.findByUserId(user.id()).stream()
                .filter(e -> e.getExamDate() != null && !e.getExamDate().isBefore(today) && !"COMPLETED".equals(e.getStatus()))
                .sorted(java.util.Comparator.comparing(AcademicExam::getExamDate)).limit(8)
                .map(e -> new ExamCountdown(e, subjectNames.getOrDefault(e.getSubjectId(), ""), ChronoUnit.DAYS.between(today, e.getExamDate()))).toList();

        List<AssignmentView> assignments = assignmentRepository.findByUserId(user.id()).stream()
                .filter(a -> a.getDueDate() != null && !"GRADED".equals(a.getStatus()) && !"SUBMITTED".equals(a.getStatus()))
                .sorted(java.util.Comparator.comparing(AcademicAssignment::getDueDate)).limit(10)
                .map(a -> new AssignmentView(a, subjectNames.getOrDefault(a.getSubjectId(), ""), ChronoUnit.DAYS.between(today, a.getDueDate()))).toList();

        List<StudySession> sessions = sessionRepository.findByUserId(user.id());
        int minutes7 = sessions.stream().filter(s -> s.isCompleted() && s.getSessionDate() != null && !s.getSessionDate().isBefore(today.minusDays(6)) && !s.getSessionDate().isAfter(today)).mapToInt(StudySession::getDurationMinutes).sum();
        int minutes30 = sessions.stream().filter(s -> s.isCompleted() && s.getSessionDate() != null && !s.getSessionDate().isBefore(today.minusDays(29)) && !s.getSessionDate().isAfter(today)).mapToInt(StudySession::getDurationMinutes).sum();
        int count7 = (int) sessions.stream().filter(s -> s.isCompleted() && s.getSessionDate() != null && !s.getSessionDate().isBefore(today.minusDays(6)) && !s.getSessionDate().isAfter(today)).count();
        List<StudyPlan> plans = planRepository.findByUserId(user.id()).stream().filter(StudyPlan::isActive).toList();
        return new AcademicsOverview(progresses, exams, assignments, minutes7, minutes30, count7, plans);
    }
}
