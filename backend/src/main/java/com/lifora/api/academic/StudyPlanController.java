package com.lifora.api.academic;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/study-plans")
public class StudyPlanController extends BaseOwnedController<StudyPlan> {
    public StudyPlanController(StudyPlanRepository repo, Validator validator) {
        super(repo, validator);
    }
}
