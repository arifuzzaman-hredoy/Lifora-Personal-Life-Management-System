package com.lifora.api.task;

import com.lifora.api.common.BaseOwnedController;
import com.lifora.api.security.AuthUser;
import com.lifora.api.task.TaskDtos.*;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tasks")
public class TaskController extends BaseOwnedController<Task> {
    private final TaskWorkflowService workflow;

    public TaskController(TaskRepository repo, Validator validator, TaskWorkflowService workflow) {
        super(repo, validator);
        this.workflow = workflow;
    }

    @PostMapping("/{id}/complete")
    public CompleteResult complete(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return workflow.complete(user.id(), id);
    }

    @PostMapping("/{id}/reopen")
    public Task reopen(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return workflow.reopen(user.id(), id);
    }

    @GetMapping("/summary")
    public TaskSummary summary(@AuthenticationPrincipal AuthUser user) {
        return workflow.summary(user.id());
    }

    @GetMapping("/{id}/subtasks")
    public List<Task> subtasks(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return workflow.subtasks(user.id(), id);
    }

    @GetMapping("/{id}/dependencies")
    public List<DependencyView> dependencies(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return workflow.dependencies(user.id(), id);
    }

    @PostMapping("/{id}/dependencies")
    @ResponseStatus(HttpStatus.CREATED)
    public DependencyView addDependency(@PathVariable Long id, @Valid @RequestBody DependencyRequest request, @AuthenticationPrincipal AuthUser user) {
        return workflow.addDependency(user.id(), id, request.dependsOnTaskId());
    }

    @DeleteMapping("/{id}/dependencies/{dependencyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeDependency(@PathVariable Long id, @PathVariable Long dependencyId, @AuthenticationPrincipal AuthUser user) {
        workflow.removeDependency(user.id(), id, dependencyId);
    }
}
