package com.lifora.api.career;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/learning-sessions")
public class LearningSessionController extends BaseOwnedController<LearningSession> {
    public LearningSessionController(LearningSessionRepository repo, Validator validator) {
        super(repo, validator);
    }
}
