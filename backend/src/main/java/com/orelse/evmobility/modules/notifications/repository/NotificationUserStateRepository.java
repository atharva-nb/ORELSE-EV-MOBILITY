package com.orelse.evmobility.modules.notifications.repository;

import com.orelse.evmobility.modules.notifications.entity.NotificationUserState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface NotificationUserStateRepository extends JpaRepository<NotificationUserState, UUID> {

    Optional<NotificationUserState> findByNotificationIdAndUserId(UUID notificationId, UUID userId);

    List<NotificationUserState> findByUserIdAndNotificationIdIn(UUID userId, Collection<UUID> notificationIds);
}
