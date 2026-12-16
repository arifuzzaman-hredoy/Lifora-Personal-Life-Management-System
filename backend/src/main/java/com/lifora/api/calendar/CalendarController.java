package com.lifora.api.calendar;

import com.lifora.api.academic.AcademicAssignment;
import com.lifora.api.academic.AcademicAssignmentRepository;
import com.lifora.api.academic.AcademicExam;
import com.lifora.api.academic.AcademicExamRepository;
import com.lifora.api.calendar.CalendarDtos.CalendarItem;
import com.lifora.api.common.ApiException;
import com.lifora.api.routine.Activity;
import com.lifora.api.routine.ActivityRepository;
import com.lifora.api.routine.RoutineService;
import com.lifora.api.security.AuthUser;
import com.lifora.api.social.SocialCommitment;
import com.lifora.api.social.SocialCommitmentRepository;
import com.lifora.api.task.Task;
import com.lifora.api.task.TaskRepository;
import com.lifora.api.user.PreferenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/v1/calendar")
@RequiredArgsConstructor
public class CalendarController {
    private final CalendarEventRepository eventRepository;
    private final TaskRepository taskRepository;
    private final AcademicExamRepository examRepository;
    private final AcademicAssignmentRepository assignmentRepository;
    private final ActivityRepository activityRepository;
    private final SocialCommitmentRepository socialRepository;
    private final PreferenceService preferenceService;

    @GetMapping
    public List<CalendarItem> range(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                    @AuthenticationPrincipal AuthUser user) {
        if (to.isBefore(from)) throw ApiException.badRequest("'to' must be on or after 'from'");
        if (from.plusDays(93).isBefore(to)) throw ApiException.badRequest("Calendar range is limited to 94 days");
        ZoneId zone;
        try {
            zone = ZoneId.of(preferenceService.getOrCreate(user.id()).getTimezone());
        } catch (Exception e) {
            zone = ZoneId.of("Asia/Dhaka");
        }
        List<CalendarItem> items = new ArrayList<>();
        Instant fromInstant = from.atStartOfDay(zone).toInstant();
        Instant toInstant = to.plusDays(1).atStartOfDay(zone).toInstant();

        for (CalendarEvent e : eventRepository.findByUserId(user.id())) {
            if (e.getStartAt() == null) continue;
            Instant end = e.getEndAt() != null ? e.getEndAt() : e.getStartAt();
            if (e.getStartAt().isBefore(toInstant) && !end.isBefore(fromInstant)) {
                ZonedDateTime s = e.getStartAt().atZone(zone);
                ZonedDateTime en = end.atZone(zone);
                items.add(new CalendarItem(e.getId(), "event", e.getTitle(), e.getEventType(), s.toLocalDate(),
                        e.isAllDay() ? null : s.toLocalTime(), e.isAllDay() ? null : en.toLocalTime(), "SCHEDULED", "NORMAL", e.getLocation()));
            }
        }
        for (Task t : taskRepository.findByUserId(user.id())) {
            if (t.getDueDate() != null && !t.getDueDate().isBefore(from) && !t.getDueDate().isAfter(to)) {
                items.add(new CalendarItem(t.getId(), "task", t.getTitle(), "TASK", t.getDueDate(), t.getDueTime(), null, t.getStatus(), t.getPriority(), t.getCategory()));
            }
        }
        for (AcademicExam e : examRepository.findByUserId(user.id())) {
            if (e.getExamDate() != null && !e.getExamDate().isBefore(from) && !e.getExamDate().isAfter(to)) {
                items.add(new CalendarItem(e.getId(), "exam", e.getTitle(), "EXAM", e.getExamDate(), e.getStartTime(), null, e.getStatus(), "HIGH", e.getLocation()));
            }
        }
        for (AcademicAssignment a : assignmentRepository.findByUserId(user.id())) {
            if (a.getDueDate() != null && !a.getDueDate().isBefore(from) && !a.getDueDate().isAfter(to)) {
                items.add(new CalendarItem(a.getId(), "assignment", a.getTitle(), "ASSIGNMENT", a.getDueDate(), a.getDueTime(), null, a.getStatus(), "HIGH", a.getGrade()));
            }
        }
        for (SocialCommitment s : socialRepository.findByUserId(user.id())) {
            if (s.getEventDate() != null) {
                for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                    boolean matches = s.getEventDate().equals(d) || (s.isRecurringYearly() && s.getEventDate().getMonth() == d.getMonth() && s.getEventDate().getDayOfMonth() == d.getDayOfMonth());
                    if (matches) {
                        items.add(new CalendarItem(s.getId(), "social", s.getTitle(), s.getType(), d, s.getEventTime(), null,
                                s.isCompleted() ? "DONE" : "UPCOMING", "NORMAL", s.getPersonName()));
                    }
                }
            }
        }
        for (Activity a : activityRepository.findByUserId(user.id())) {
            if (!Boolean.TRUE.equals(a.isActive())) continue;
            for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                if (RoutineService.hasDay(a.getDaysOfWeek(), d.getDayOfWeek().getValue())) {
                    items.add(new CalendarItem(a.getId(), "activity", a.getTitle(), "ROUTINE", d, a.getStartTime(), a.getEndTime(), "SCHEDULED", "NORMAL", a.getCategory()));
                }
            }
        }
        items.sort(Comparator.comparing(CalendarItem::date)
                .thenComparing(i -> i.startTime() == null ? LocalTime.MIN : i.startTime())
                .thenComparing(CalendarItem::title, Comparator.nullsLast(String::compareTo)));
        return items;
    }
}
