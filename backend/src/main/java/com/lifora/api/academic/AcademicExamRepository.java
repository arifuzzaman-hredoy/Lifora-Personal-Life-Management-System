package com.lifora.api.academic;

import com.lifora.api.common.OwnedRepository;

import java.time.LocalDate;
import java.util.List;

public interface AcademicExamRepository extends OwnedRepository<AcademicExam> {
    List<AcademicExam> findByUserIdAndExamDateGreaterThanEqualOrderByExamDateAsc(Long userId, LocalDate date);
    List<AcademicExam> findByUserIdAndTitleContainingIgnoreCase(Long userId, String title);
}
