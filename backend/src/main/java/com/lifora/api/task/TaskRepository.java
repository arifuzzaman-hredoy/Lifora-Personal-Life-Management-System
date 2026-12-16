package com.lifora.api.task;

import com.lifora.api.common.OwnedRepository;

import java.time.LocalDate;
import java.util.List;

public interface TaskRepository extends OwnedRepository<Task> {
    List<Task> findByUserIdAndParentTaskIdOrderByIdAsc(Long userId, Long parentTaskId);
    List<Task> findByUserIdAndDueDateBetweenAndStatusNot(Long userId, LocalDate from, LocalDate to, String status);
    List<Task> findByUserIdAndTitleContainingIgnoreCase(Long userId, String title);
}
