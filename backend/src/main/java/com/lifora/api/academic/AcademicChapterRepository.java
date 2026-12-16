package com.lifora.api.academic;

import com.lifora.api.common.OwnedRepository;

import java.util.List;

public interface AcademicChapterRepository extends OwnedRepository<AcademicChapter> {
    List<AcademicChapter> findByUserIdAndSubjectIdOrderByChapterNumberAsc(Long userId, Long subjectId);
}
