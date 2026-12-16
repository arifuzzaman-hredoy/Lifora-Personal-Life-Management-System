package com.lifora.api.academic;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class AcademicDtos {
    public record SubjectProgress(AcademicSubject subject, int chaptersTotal, int chaptersCompleted, int chaptersInProgress,
                                  BigDecimal estimatedHours, BigDecimal completedHours, double progressPercent) {}
    public record ExamCountdown(AcademicExam exam, String subjectName, long daysLeft) {}
    public record AssignmentView(AcademicAssignment assignment, String subjectName, Long daysLeft) {}
    public record AcademicsOverview(List<SubjectProgress> subjects, List<ExamCountdown> upcomingExams,
                                    List<AssignmentView> upcomingAssignments, int studyMinutes7d, int studyMinutes30d,
                                    int sessions7d, List<StudyPlan> activePlans) {}
}
