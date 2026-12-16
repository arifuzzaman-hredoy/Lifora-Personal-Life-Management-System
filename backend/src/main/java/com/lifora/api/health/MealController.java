package com.lifora.api.health;

import com.lifora.api.common.BaseOwnedController;
import jakarta.validation.Validator;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/meals")
public class MealController extends BaseOwnedController<Meal> {
    public MealController(MealRepository repo, Validator validator) {
        super(repo, validator);
    }
}
