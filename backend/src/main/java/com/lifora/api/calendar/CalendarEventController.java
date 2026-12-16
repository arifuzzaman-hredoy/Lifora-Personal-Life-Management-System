package com.lifora.api.calendar;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/events")
public class CalendarEventController extends BaseOwnedController<CalendarEvent> {
    public CalendarEventController(CalendarEventRepository repo, Validator validator) {
        super(repo, validator);
    }
}
