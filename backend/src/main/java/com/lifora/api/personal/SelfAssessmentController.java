package com.lifora.api.personal;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/self-assessments")
public class SelfAssessmentController extends BaseOwnedController<SelfAssessment> {
    public SelfAssessmentController(SelfAssessmentRepository repo, Validator validator) {
        super(repo, validator);
    }
}
