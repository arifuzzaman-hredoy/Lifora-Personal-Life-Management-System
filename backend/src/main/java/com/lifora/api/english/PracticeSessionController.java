package com.lifora.api.english;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/practice-sessions")
public class PracticeSessionController extends BaseOwnedController<PracticeSession> {
    public PracticeSessionController(PracticeSessionRepository repo, Validator validator) {
        super(repo, validator);
    }
}
