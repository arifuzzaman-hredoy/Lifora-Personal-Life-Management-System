package com.lifora.api.career;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/career-skills")
public class CareerSkillController extends BaseOwnedController<CareerSkill> {
    public CareerSkillController(CareerSkillRepository repo, Validator validator) {
        super(repo, validator);
    }
}
