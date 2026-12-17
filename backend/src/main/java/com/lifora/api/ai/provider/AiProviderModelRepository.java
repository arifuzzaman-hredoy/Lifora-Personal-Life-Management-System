package com.lifora.api.ai.provider;

import com.lifora.api.common.OwnedRepository;

import java.util.List;
import java.util.Optional;

public interface AiProviderModelRepository extends OwnedRepository<AiProviderModel> {
    List<AiProviderModel> findByUserIdOrderByProviderAscDisplayNameAscModelIdAsc(Long userId);

    List<AiProviderModel> findByProviderConfigIdAndUserIdOrderByModelIdAsc(Long providerConfigId, Long userId);

    Optional<AiProviderModel> findFirstByUserIdAndProviderAndModelId(Long userId, String provider, String modelId);

    void deleteByProviderConfigIdAndUserId(Long providerConfigId, Long userId);

    void deleteByUserIdAndProvider(Long userId, String provider);

    long countByUserId(Long userId);
}
