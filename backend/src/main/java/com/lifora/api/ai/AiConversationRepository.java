package com.lifora.api.ai;

import com.lifora.api.common.OwnedRepository;

import java.util.List;

public interface AiConversationRepository extends OwnedRepository<AiConversation> {
    List<AiConversation> findByUserIdOrderByUpdatedAtDescIdDesc(Long userId);
}
