package com.lifora.api.care;

import java.time.Instant;
import java.time.LocalDate;

public class PersonalCareDtos {
    public record TodayCare(PersonalCareTask task, boolean completed, Instant completedAt) {}
    public record CareLogRequest(LocalDate date, Boolean completed) {}
}
