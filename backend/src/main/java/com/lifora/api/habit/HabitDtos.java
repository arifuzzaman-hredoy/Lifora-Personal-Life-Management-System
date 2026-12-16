package com.lifora.api.habit;

import java.time.LocalDate;
import java.util.List;

public class HabitDtos {
    public record LogPoint(LocalDate date, boolean completed) {}
    public record HabitOverview(Habit habit, boolean todayCompleted, int currentStreak, int bestStreak,
                                int periodCompleted, int periodTarget, double periodProgress,
                                double completionRate, int completedInRange, List<LogPoint> logs) {}
    public record ToggleResult(boolean completed, int currentStreak, int periodCompleted, int periodTarget) {}
}
