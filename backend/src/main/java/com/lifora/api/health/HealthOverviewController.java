package com.lifora.api.health;

import com.lifora.api.health.HealthDtos.DayPoint;
import com.lifora.api.health.HealthDtos.HealthOverview;
import com.lifora.api.security.AuthUser;
import com.lifora.api.user.PreferenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@RestController
@RequestMapping("/api/v1/health")
@RequiredArgsConstructor
public class HealthOverviewController {
    private final WorkoutRepository workoutRepository;
    private final MealRepository mealRepository;
    private final WaterLogRepository waterLogRepository;
    private final SleepRecordRepository sleepRepository;
    private final PreferenceService preferenceService;

    @GetMapping("/overview")
    public HealthOverview overview(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                   @AuthenticationPrincipal AuthUser user) {
        ZoneId zone;
        try {
            zone = ZoneId.of(preferenceService.getOrCreate(user.id()).getTimezone());
        } catch (Exception e) {
            zone = ZoneId.of("Asia/Dhaka");
        }
        LocalDate day = date != null ? date : LocalDate.now(zone);
        Long uid = user.id();
        List<Workout> allWorkouts = workoutRepository.findByUserId(uid);
        List<Meal> allMeals = mealRepository.findByUserId(uid);
        List<WaterLog> allWater = waterLogRepository.findByUserId(uid);
        List<SleepRecord> allSleep = sleepRepository.findByUserId(uid);

        List<Workout> todayWorkouts = allWorkouts.stream().filter(w -> day.equals(w.getWorkoutDate())).toList();
        todayWorkouts.forEach(w -> {});
        List<Meal> todayMeals = allMeals.stream().filter(m -> day.equals(m.getMealDate())).toList();
        int waterMl = allWater.stream().filter(w -> day.equals(w.getLogDate())).mapToInt(WaterLog::getAmountMl).sum();
        SleepRecord sleep = allSleep.stream().filter(s -> day.equals(s.getSleepDate())).findFirst().orElse(null);

        int completed = (int) todayWorkouts.stream().filter(w -> "COMPLETED".equals(w.getStatus())).count();
        int workoutMinutes = todayWorkouts.stream().filter(w -> "COMPLETED".equals(w.getStatus())).mapToInt(Workout::getDurationMinutes).sum();
        int caloriesBurned = todayWorkouts.stream().filter(w -> "COMPLETED".equals(w.getStatus()))
                .mapToInt(w -> w.getCaloriesBurned() == null ? 0 : w.getCaloriesBurned()).sum();
        int caloriesConsumed = todayMeals.stream().mapToInt(m -> m.getCalories() == null ? 0 : m.getCalories()).sum();
        BigDecimal protein = todayMeals.stream().map(m -> m.getProteinG() == null ? BigDecimal.ZERO : m.getProteinG())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<DayPoint> week = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate d = day.minusDays(i);
            int w = allWater.stream().filter(x -> d.equals(x.getLogDate())).mapToInt(WaterLog::getAmountMl).sum();
            int wm = allWorkouts.stream().filter(x -> d.equals(x.getWorkoutDate()) && "COMPLETED".equals(x.getStatus())).mapToInt(Workout::getDurationMinutes).sum();
            int sm = allSleep.stream().filter(x -> d.equals(x.getSleepDate())).mapToInt(SleepRecord::getDurationMinutes).findFirst().orElse(0);
            int cal = allMeals.stream().filter(x -> d.equals(x.getMealDate())).mapToInt(m -> m.getCalories() == null ? 0 : m.getCalories()).sum();
            week.add(new DayPoint(d, w, wm, sm, cal));
        }
        return new HealthOverview(day, todayWorkouts.size(), completed, workoutMinutes, caloriesBurned,
                todayMeals.size(), caloriesConsumed, protein, waterMl, 2000,
                sleep != null ? sleep.getDurationMinutes() : null, sleep != null ? sleep.getQuality() : null,
                todayWorkouts, todayMeals, week);
    }
}
