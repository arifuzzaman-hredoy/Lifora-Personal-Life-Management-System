package com.lifora.api.academic;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/subjects")
public class AcademicSubjectController extends BaseOwnedController<AcademicSubject> {
    public AcademicSubjectController(AcademicSubjectRepository repo, Validator validator) {
        super(repo, validator);
    }
}
