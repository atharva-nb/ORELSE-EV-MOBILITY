package com.orelse.evmobility.modules.notifications.repository;

import com.orelse.evmobility.modules.notifications.entity.Notification;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationCategory;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationSeverity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    @Query("""
        SELECT n FROM Notification n
        WHERE (:organizationId IS NULL OR n.organizationId = :organizationId)
          AND n.requiredPermission IN :allowedPermissions
          AND (n.targetUserId IS NULL OR n.targetUserId = :userId)
          AND (:driverOnly = false OR n.targetUserId = :userId)
          AND (:useSiteFilter = false OR n.siteId IN :allowedSiteIds)
          AND (:useFleetFilter = false OR n.fleetId IN :allowedFleetIds)
          AND (:category IS NULL OR n.category = :category)
          AND (:severity IS NULL OR n.severity = :severity)
          AND (:unreadOnly = false OR NOT EXISTS (
              SELECT 1 FROM NotificationUserState s
              WHERE s.notification = n AND s.userId = :userId AND s.isRead = true
          ))
        ORDER BY n.createdAt DESC
    """)
    Page<Notification> findScopedNotifications(
            @Param("organizationId") UUID organizationId,
            @Param("userId") UUID userId,
            @Param("allowedPermissions") Collection<String> allowedPermissions,
            @Param("driverOnly") boolean driverOnly,
            @Param("useSiteFilter") boolean useSiteFilter,
            @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
            @Param("useFleetFilter") boolean useFleetFilter,
            @Param("allowedFleetIds") Collection<UUID> allowedFleetIds,
            @Param("category") NotificationCategory category,
            @Param("severity") NotificationSeverity severity,
            @Param("unreadOnly") boolean unreadOnly,
            Pageable pageable
    );

    @Query("""
        SELECT COUNT(n) FROM Notification n
        WHERE (:organizationId IS NULL OR n.organizationId = :organizationId)
          AND n.requiredPermission IN :allowedPermissions
          AND (n.targetUserId IS NULL OR n.targetUserId = :userId)
          AND (:driverOnly = false OR n.targetUserId = :userId)
          AND (:useSiteFilter = false OR n.siteId IN :allowedSiteIds)
          AND (:useFleetFilter = false OR n.fleetId IN :allowedFleetIds)
          AND NOT EXISTS (
              SELECT 1 FROM NotificationUserState s
              WHERE s.notification = n AND s.userId = :userId AND s.isRead = true
          )
    """)
    long countUnreadScopedNotifications(
            @Param("organizationId") UUID organizationId,
            @Param("userId") UUID userId,
            @Param("allowedPermissions") Collection<String> allowedPermissions,
            @Param("driverOnly") boolean driverOnly,
            @Param("useSiteFilter") boolean useSiteFilter,
            @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
            @Param("useFleetFilter") boolean useFleetFilter,
            @Param("allowedFleetIds") Collection<UUID> allowedFleetIds
    );

    @Query("""
        SELECT n FROM Notification n
        WHERE (:organizationId IS NULL OR n.organizationId = :organizationId)
          AND n.requiredPermission IN :allowedPermissions
          AND (n.targetUserId IS NULL OR n.targetUserId = :userId)
          AND (:driverOnly = false OR n.targetUserId = :userId)
          AND (:useSiteFilter = false OR n.siteId IN :allowedSiteIds)
          AND (:useFleetFilter = false OR n.fleetId IN :allowedFleetIds)
          AND NOT EXISTS (
              SELECT 1 FROM NotificationUserState s
              WHERE s.notification = n AND s.userId = :userId AND s.isRead = true
          )
    """)
    List<Notification> findAllUnreadScopedNotifications(
            @Param("organizationId") UUID organizationId,
            @Param("userId") UUID userId,
            @Param("allowedPermissions") Collection<String> allowedPermissions,
            @Param("driverOnly") boolean driverOnly,
            @Param("useSiteFilter") boolean useSiteFilter,
            @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
            @Param("useFleetFilter") boolean useFleetFilter,
            @Param("allowedFleetIds") Collection<UUID> allowedFleetIds
    );

    boolean existsByCategoryAndReferenceTypeAndReferenceIdAndCreatedAtAfter(
            NotificationCategory category,
            String referenceType,
            String referenceId,
            Instant since
    );
}
