package com.lifora.api.task;

import com.lifora.api.common.OwnedRepository;

import java.util.Optional;

public interface TaskDependencyRepository extends OwnedRepository<TaskDependency> {
    Optional<TaskDependency> findByTaskIdAndDependsOnTaskId(Long taskId, Long dependsOnTaskId);
}
