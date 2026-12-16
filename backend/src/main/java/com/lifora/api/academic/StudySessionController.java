package com.lifora.api.academic;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/study-sessions")
public class StudySessionController extends BaseOwnedController<StudySession> {
    public StudySessionController(StudySessionRepository repo, Validator validator) {
        super(repo, validator);
    }
}
