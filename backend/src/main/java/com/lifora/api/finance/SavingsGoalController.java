package com.lifora.api.finance;

import com.lifora.api.common.ApiException;
import com.lifora.api.common.BaseOwnedController;
import com.lifora.api.finance.FinanceDtos.ContributionRequest;
import com.lifora.api.security.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/savings-goals")
public class SavingsGoalController extends BaseOwnedController<SavingsGoal> {
    private final SavingsGoalRepository goalRepository;
    private final SavingsContributionRepository contributionRepository;

    public SavingsGoalController(SavingsGoalRepository repo, Validator validator, SavingsContributionRepository contributionRepository) {
        super(repo, validator);
        this.goalRepository = repo;
        this.contributionRepository = contributionRepository;
    }

    @GetMapping("/{id}/contributions")
    public List<SavingsContribution> contributions(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        service.get(id, user.id());
        return contributionRepository.findByUserIdAndGoalIdOrderByContributionDateDescIdDesc(user.id(), id);
    }

    @PostMapping("/{id}/contribute")
    @Transactional
    public SavingsGoal contribute(@PathVariable Long id, @Valid @RequestBody ContributionRequest request, @AuthenticationPrincipal AuthUser user) {
        SavingsGoal goal = goalRepository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Savings goal not found"));
        SavingsContribution c = new SavingsContribution();
        c.setUserId(user.id());
        c.setGoalId(id);
        c.setAmount(request.amount());
        c.setContributionDate(request.contributionDate() != null ? request.contributionDate() : LocalDate.now());
        c.setNote(request.note());
        contributionRepository.save(c);
        BigDecimal current = goal.getCurrentAmount() == null ? BigDecimal.ZERO : goal.getCurrentAmount();
        goal.setCurrentAmount(current.add(request.amount()));
        if (goal.getCurrentAmount().compareTo(goal.getTargetAmount()) >= 0 && "ACTIVE".equals(goal.getStatus())) {
            goal.setStatus("COMPLETED");
        }
        return goalRepository.save(goal);
    }

    @DeleteMapping("/{id}/contributions/{contributionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void deleteContribution(@PathVariable Long id, @PathVariable Long contributionId, @AuthenticationPrincipal AuthUser user) {
        SavingsGoal goal = goalRepository.findByIdAndUserId(id, user.id()).orElseThrow(() -> ApiException.notFound("Savings goal not found"));
        SavingsContribution c = contributionRepository.findByIdAndUserId(contributionId, user.id()).orElseThrow(() -> ApiException.notFound("Contribution not found"));
        if (!goal.getId().equals(c.getGoalId())) throw ApiException.notFound("Contribution not found for this goal");
        contributionRepository.delete(c);
        BigDecimal current = goal.getCurrentAmount() == null ? BigDecimal.ZERO : goal.getCurrentAmount();
        goal.setCurrentAmount(current.subtract(c.getAmount()).max(BigDecimal.ZERO));
        if ("COMPLETED".equals(goal.getStatus()) && goal.getCurrentAmount().compareTo(goal.getTargetAmount()) < 0) {
            goal.setStatus("ACTIVE");
        }
        goalRepository.save(goal);
    }
}
