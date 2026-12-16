package com.lifora.api.task;

import jakarta.validation.constraints.NotNull;

public class TaskDtos {
    public record TaskCompletedEvent(Long userId, Long taskId, String title) {}
    public record CompleteResult(Task task, Task nextOccurrence) {}
    public record TaskSummary(int total, int todo, int inProgress, int done, int cancelled, int overdue, int dueToday, int completedToday) {}
    public record DependencyRequest(@NotNull Long dependsOnTaskId) {}
    public record DependencyView(Long id, Long taskId, Long dependsOnTaskId, String dependsOnTitle, String dependsOnStatus) {}
}
