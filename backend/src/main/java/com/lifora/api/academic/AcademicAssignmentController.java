package com.lifora.api.academic;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assignments")
public class AcademicAssignmentController extends BaseOwnedController<AcademicAssignment> {
    public AcademicAssignmentController(AcademicAssignmentRepository repo, Validator validator) {
        super(repo, validator);
    }
}
