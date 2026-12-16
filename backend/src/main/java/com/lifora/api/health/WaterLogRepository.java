package com.lifora.api.health;

import com.lifora.api.common.OwnedRepository;

import java.time.LocalDate;
import java.util.List;

public interface WaterLogRepository extends OwnedRepository<WaterLog> {
    List<WaterLog> findByUserIdAndLogDateOrderByIdDesc(Long userId, LocalDate logDate);
}
