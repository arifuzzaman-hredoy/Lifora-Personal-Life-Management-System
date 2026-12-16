package com.lifora.api.career;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/certifications")
public class CertificationController extends BaseOwnedController<Certification> {
    public CertificationController(CertificationRepository repo, Validator validator) {
        super(repo, validator);
    }
}
