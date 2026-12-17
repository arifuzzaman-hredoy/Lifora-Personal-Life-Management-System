package com.lifora.api.ai.provider;

import com.lifora.api.common.OwnedRepository;

import java.util.List;

public interface AiFailoverEventRepository extends OwnedRepository<AiFailoverEvent> {
    List<AiFailoverEvent> findTop30ByUserIdOrderByIdDesc(Long userId);
}
