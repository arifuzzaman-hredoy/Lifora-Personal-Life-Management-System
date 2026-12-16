package com.lifora.api.career;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/job-applications")
public class JobApplicationController extends BaseOwnedController<JobApplication> {
    public JobApplicationController(JobApplicationRepository repo, Validator validator) {
        super(repo, validator);
    }
}
