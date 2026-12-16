package com.lifora.api.goal;

import com.lifora.api.common.BaseOwnedController;
import com.lifora.api.security.AuthUser;
import jakarta.validation.Validator;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1/goals")
public class GoalController extends BaseOwnedController<Goal> {
    public GoalController(GoalRepository repo, Validator validator) {
        super(repo, validator);
    }

    public record ProgressRequest(@NotNull @DecimalMin("0") BigDecimal currentValue) {}

    @PatchMapping("/{id}/progress")
    public Goal updateProgress(@PathVariable Long id, @RequestBody ProgressRequest request, @AuthenticationPrincipal AuthUser user) {
        Goal goal = service.get(id, user.id());
        goal.setCurrentValue(request.currentValue());
        if (goal.getTargetValue() != null && goal.getTargetValue().signum() > 0
                && request.currentValue().compareTo(goal.getTargetValue()) >= 0 && "ACTIVE".equals(goal.getStatus())) {
            goal.setStatus("COMPLETED");
        }
        return service.save(goal, user.id());
    }
}
