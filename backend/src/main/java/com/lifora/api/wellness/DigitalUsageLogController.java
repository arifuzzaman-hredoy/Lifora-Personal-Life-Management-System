package com.lifora.api.wellness;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/digital-usage")
public class DigitalUsageLogController extends BaseOwnedController<DigitalUsageLog> {
    public DigitalUsageLogController(DigitalUsageLogRepository repo, Validator validator) {
        super(repo, validator);
    }
}
