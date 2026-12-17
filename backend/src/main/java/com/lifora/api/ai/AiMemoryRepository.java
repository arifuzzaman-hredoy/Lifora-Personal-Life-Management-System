package com.lifora.api.ai;

import com.lifora.api.common.OwnedRepository;

import java.util.List;
import java.util.Optional;

public interface AiMemoryRepository extends OwnedRepository<AiMemory> {
    List<AiMemory> findByUserIdAndConfirmedTrueOrderByUpdatedAtDesc(Long userId);

    List<AiMemory> findByUserIdAndConfirmedTrueOrderByImportanceDescUpdatedAtDesc(Long userId);

    Optional<AiMemory> findFirstByUserIdAndContentIgnoreCase(Long userId, String content);
}
