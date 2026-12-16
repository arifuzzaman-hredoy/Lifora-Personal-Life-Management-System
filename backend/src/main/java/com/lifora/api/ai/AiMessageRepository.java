package com.lifora.api.ai;

import com.lifora.api.common.OwnedRepository;

import java.util.List;

public interface AiMessageRepository extends OwnedRepository<AiMessage> {
    List<AiMessage> findByUserIdAndConversationIdOrderByIdAsc(Long userId, Long conversationId);
    long countByUserIdAndConversationId(Long userId, Long conversationId);
    void deleteByUserIdAndConversationId(Long userId, Long conversationId);
}
