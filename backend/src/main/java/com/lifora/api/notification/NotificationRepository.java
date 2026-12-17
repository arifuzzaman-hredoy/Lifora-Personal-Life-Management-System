package com.lifora.api.notification;

import com.lifora.api.common.OwnedRepository;

import java.time.Instant;
import java.util.List;

public interface NotificationRepository extends OwnedRepository<Notification> {
    List<Notification> findByUserIdAndReadFalseOrderByIdDesc(Long userId);
    List<Notification> findTop5ByUserIdAndDeliveredAtIsNotNullOrderByIdDesc(Long userId);
    List<Notification> findByDeliveredAtIsNullAndScheduledAtLessThanEqualOrderByScheduledAtAsc(Instant now);
    List<Notification> findByUserIdAndReadFalseAndScheduledAtLessThanEqualAndDesktopDeliveredAtIsNullOrderByScheduledAtAsc(Long userId, Instant now);
    long countByUserIdAndReadFalse(Long userId);
    boolean existsByUserIdAndSourceAndSourceRef(Long userId, String source, String sourceRef);
    List<Notification> findByUserIdAndSourceAndSourceRef(Long userId, String source, String sourceRef);
}
