package com.lifora.api.ai.provider;

import com.lifora.api.common.OwnedRepository;

import java.util.List;
import java.util.Optional;

public interface AiProviderConfigRepository extends OwnedRepository<AiProviderConfig> {
    List<AiProviderConfig> findByUserIdAndEnabledTrueOrderByPriorityAscIdAsc(Long userId);

    List<AiProviderConfig> findByUserIdOrderByPriorityAscIdAsc(Long userId);

    List<AiProviderConfig> findByUserIdAndProviderOrderByPriorityAscIdAsc(Long userId, String provider);

    Optional<AiProviderConfig> findFirstByUserIdAndProvider(Long userId, String provider);
}
