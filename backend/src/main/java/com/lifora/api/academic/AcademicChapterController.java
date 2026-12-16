package com.lifora.api.academic;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/chapters")
public class AcademicChapterController extends BaseOwnedController<AcademicChapter> {
    public AcademicChapterController(AcademicChapterRepository repo, Validator validator) {
        super(repo, validator);
    }
}
