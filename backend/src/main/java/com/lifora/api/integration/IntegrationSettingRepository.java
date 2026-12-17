package com.lifora.api.integration;

import com.lifora.api.common.OwnedRepository;

import java.util.Optional;

public interface IntegrationSettingRepository extends OwnedRepository<IntegrationSetting> {
    Optional<IntegrationSetting> findByUserIdAndType(Long userId, String type);
}
