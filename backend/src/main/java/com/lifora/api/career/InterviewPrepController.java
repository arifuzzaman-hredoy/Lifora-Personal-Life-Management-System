package com.lifora.api.career;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/interview-preps")
public class InterviewPrepController extends BaseOwnedController<InterviewPrep> {
    public InterviewPrepController(InterviewPrepRepository repo, Validator validator) {
        super(repo, validator);
    }
}
