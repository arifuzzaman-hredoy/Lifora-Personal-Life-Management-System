package com.lifora.api.task;

import com.lifora.api.common.ApiException;
import com.lifora.api.task.TaskDtos.*;
import com.lifora.api.user.PreferenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TaskWorkflowService {
    private final TaskRepository taskRepository;
    private final TaskDependencyRepository dependencyRepository;
    private final PreferenceService preferenceService;
    private final ApplicationEventPublisher eventPublisher;

    private ZoneId zone(Long userId) {
        try {
            return ZoneId.of(preferenceService.getOrCreate(userId).getTimezone());
        } catch (Exception e) {
            return ZoneId.of("Asia/Dhaka");
        }
    }

    @Transactional
    public CompleteResult complete(Long userId, Long taskId) {
        Task task = taskRepository.findByIdAndUserId(taskId, userId)
                .orElseThrow(() -> ApiException.notFound("Task not found"));
        if ("DONE".equals(task.getStatus())) {
            return new CompleteResult(task, null);
        }
        if (task.getParentTaskId() != null) {
            Task parent = taskRepository.findByIdAndUserId(task.getParentTaskId(), userId).orElse(null);
            if (parent != null && !"DONE".equals(parent.getStatus())) {
                // Completing a subtask does not automatically complete the parent, but it is allowed.
            }
        }
        task.setStatus("DONE");
        task.setCompletedAt(Instant.now());
        task = taskRepository.save(task);

        Task next = null;
        String recurrence = task.getRecurrence() == null ? "NONE" : task.getRecurrence().toUpperCase(Locale.ROOT);
        if (Set.of("DAILY", "WEEKLY", "MONTHLY").contains(recurrence)) {
            LocalDate base = task.getDueDate() != null ? task.getDueDate() : LocalDate.now(zone(userId));
            LocalDate nextDate = switch (recurrence) {
                case "DAILY" -> base.plusDays(1);
                case "WEEKLY" -> base.plusWeeks(1);
                default -> base.plusMonths(1);
            };
            next = new Task();
            next.setUserId(userId);
            next.setTitle(task.getTitle());
            next.setDescription(task.getDescription());
            next.setPriority(task.getPriority());
            next.setStatus("TODO");
            next.setDueDate(nextDate);
            next.setDueTime(task.getDueTime());
            next.setCategory(task.getCategory());
            next.setRecurrence(task.getRecurrence());
            next.setReminderMinutes(task.getReminderMinutes());
            next.setParentTaskId(null);
            next = taskRepository.save(next);
        }
        eventPublisher.publishEvent(new TaskCompletedEvent(userId, task.getId(), task.getTitle()));
        return new CompleteResult(task, next);
    }

    @Transactional
    public Task reopen(Long userId, Long taskId) {
        Task task = taskRepository.findByIdAndUserId(taskId, userId)
                .orElseThrow(() -> ApiException.notFound("Task not found"));
        task.setStatus("TODO");
        task.setCompletedAt(null);
        return taskRepository.save(task);
    }

    public TaskSummary summary(Long userId) {
        LocalDate today = LocalDate.now(zone(userId));
        List<Task> tasks = taskRepository.findByUserId(userId);
        int todo = 0, inProgress = 0, done = 0, cancelled = 0, overdue = 0, dueToday = 0, completedToday = 0;
        ZoneId zone = zone(userId);
        for (Task t : tasks) {
            switch (t.getStatus() == null ? "TODO" : t.getStatus()) {
                case "TODO" -> todo++;
                case "IN_PROGRESS" -> inProgress++;
                case "DONE" -> done++;
                case "CANCELLED" -> cancelled++;
                default -> todo++;
            }
            boolean open = !"DONE".equals(t.getStatus()) && !"CANCELLED".equals(t.getStatus());
            if (open && t.getDueDate() != null && t.getDueDate().isBefore(today)) overdue++;
            if (open && t.getDueDate() != null && t.getDueDate().equals(today)) dueToday++;
            if ("DONE".equals(t.getStatus()) && t.getCompletedAt() != null
                    && t.getCompletedAt().atZone(zone).toLocalDate().equals(today)) completedToday++;
        }
        return new TaskSummary(tasks.size(), todo, inProgress, done, cancelled, overdue, dueToday, completedToday);
    }

    public List<Task> subtasks(Long userId, Long parentId) {
        taskRepository.findByIdAndUserId(parentId, userId).orElseThrow(() -> ApiException.notFound("Task not found"));
        return taskRepository.findByUserIdAndParentTaskIdOrderByIdAsc(userId, parentId);
    }

    public List<DependencyView> dependencies(Long userId, Long taskId) {
        taskRepository.findByIdAndUserId(taskId, userId).orElseThrow(() -> ApiException.notFound("Task not found"));
        Map<Long, Task> taskMap = taskRepository.findByUserId(userId).stream().collect(Collectors.toMap(Task::getId, t -> t));
        return dependencyRepository.findByUserId(userId).stream()
                .filter(d -> Objects.equals(d.getTaskId(), taskId))
                .map(d -> {
                    Task dep = taskMap.get(d.getDependsOnTaskId());
                    return new DependencyView(d.getId(), d.getTaskId(), d.getDependsOnTaskId(),
                            dep != null ? dep.getTitle() : "Deleted task", dep != null ? dep.getStatus() : "UNKNOWN");
                }).toList();
    }

    @Transactional
    public DependencyView addDependency(Long userId, Long taskId, Long dependsOnTaskId) {
        if (Objects.equals(taskId, dependsOnTaskId)) throw ApiException.badRequest("A task cannot depend on itself");
        Task task = taskRepository.findByIdAndUserId(taskId, userId).orElseThrow(() -> ApiException.notFound("Task not found"));
        Task dependsOn = taskRepository.findByIdAndUserId(dependsOnTaskId, userId).orElseThrow(() -> ApiException.notFound("Dependency task not found"));
        if (dependencyRepository.findByTaskIdAndDependsOnTaskId(taskId, dependsOnTaskId).isPresent()) {
            throw ApiException.conflict("This dependency already exists");
        }
        // Cycle detection: adding task -> dependsOn is invalid if dependsOn already (transitively) depends on task.
        List<TaskDependency> all = dependencyRepository.findByUserId(userId);
        Map<Long, List<Long>> graph = new HashMap<>();
        for (TaskDependency d : all) graph.computeIfAbsent(d.getTaskId(), k -> new ArrayList<>()).add(d.getDependsOnTaskId());
        Set<Long> visited = new HashSet<>();
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(dependsOnTaskId);
        while (!queue.isEmpty()) {
            Long cur = queue.poll();
            if (Objects.equals(cur, taskId)) throw ApiException.badRequest("This dependency would create a circular dependency");
            if (!visited.add(cur)) continue;
            for (Long next : graph.getOrDefault(cur, List.of())) queue.add(next);
        }
        TaskDependency d = new TaskDependency();
        d.setUserId(userId);
        d.setTaskId(task.getId());
        d.setDependsOnTaskId(dependsOn.getId());
        d = dependencyRepository.save(d);
        return new DependencyView(d.getId(), d.getTaskId(), d.getDependsOnTaskId(), dependsOn.getTitle(), dependsOn.getStatus());
    }

    @Transactional
    public void removeDependency(Long userId, Long taskId, Long dependencyId) {
        TaskDependency d = dependencyRepository.findByIdAndUserId(dependencyId, userId)
                .orElseThrow(() -> ApiException.notFound("Dependency not found"));
        if (!Objects.equals(d.getTaskId(), taskId)) throw ApiException.notFound("Dependency not found for this task");
        dependencyRepository.delete(d);
    }
}
