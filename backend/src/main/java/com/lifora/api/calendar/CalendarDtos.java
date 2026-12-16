package com.lifora.api.calendar;

import java.time.LocalDate;
import java.time.LocalTime;

public class CalendarDtos {
    public record CalendarItem(Long id, String source, String title, String type, LocalDate date, LocalTime startTime,
                               LocalTime endTime, String status, String priority, String detail) {}
}
