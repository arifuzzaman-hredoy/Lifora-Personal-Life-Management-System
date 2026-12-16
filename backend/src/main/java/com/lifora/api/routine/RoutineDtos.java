package com.lifora.api.routine;

import java.time.LocalDate;
import java.time.LocalTime;

public class RoutineDtos {
    public record LogRequest(LocalDate date, String status, String note) {}
    public record TodayItem(Activity activity, String routineName, String status, String logStatus) {}
    public record Conflict(Activity first, Activity second, String message) {}
    public record RescheduleSuggestion(LocalDate date, LocalTime startTime, LocalTime endTime, String message, boolean found) {}
    public record HistoryItem(Long id, LocalDate date, String status, Long activityId, String activityTitle, String category) {}
}
