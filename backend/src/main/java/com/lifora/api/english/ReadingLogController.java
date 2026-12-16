package com.lifora.api.english;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reading-logs")
public class ReadingLogController extends BaseOwnedController<ReadingLog> {
    public ReadingLogController(ReadingLogRepository repo, Validator validator) {
        super(repo, validator);
    }
}
