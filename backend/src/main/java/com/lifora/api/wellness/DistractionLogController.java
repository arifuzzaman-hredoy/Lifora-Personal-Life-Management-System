package com.lifora.api.wellness;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/distraction-logs")
public class DistractionLogController extends BaseOwnedController<DistractionLog> {
    public DistractionLogController(DistractionLogRepository repo, Validator validator) {
        super(repo, validator);
    }
}
