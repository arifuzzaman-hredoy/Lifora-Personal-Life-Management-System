package com.lifora.api.personal;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/achievements")
public class AchievementController extends BaseOwnedController<Achievement> {
    public AchievementController(AchievementRepository repo, Validator validator) {
        super(repo, validator);
    }
}
