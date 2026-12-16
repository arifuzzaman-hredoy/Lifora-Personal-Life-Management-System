package com.lifora.api.health;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class HealthDtos {
    public record WaterSummary(LocalDate date, int totalMl, int goalMl, List<WaterLog> entries) {}
    public record DayPoint(LocalDate date, int waterMl, int workoutMinutes, int sleepMinutes, int calories) {}
    public record HealthOverview(LocalDate date, int workoutsPlanned, int workoutsCompleted, int workoutMinutes, int caloriesBurned,
                                 int mealsLogged, int caloriesConsumed, BigDecimal proteinG, int waterMl, int waterGoalMl,
                                 Integer sleepMinutes, Integer sleepQuality, List<Workout> todayWorkouts,
                                 List<Meal> todayMeals, List<DayPoint> lastSevenDays) {}
}
