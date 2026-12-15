package com.orelse.evmobility.modules.notifications.service;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.notifications.dto.request.NotificationEmitRequest;
import com.orelse.evmobility.modules.notifications.dto.request.UpdateNotificationPreferenceRequest;
import com.orelse.evmobility.modules.notifications.dto.response.NotificationPreferenceResponse;
import com.orelse.evmobility.modules.notifications.dto.response.NotificationResponse;
import com.orelse.evmobility.modules.notifications.entity.Notification;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationCategory;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationSeverity;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

public interface NotificationService {

    PageResponse<NotificationResponse> getNotifications(
            NotificationCategory category,
            NotificationSeverity severity,
            Boolean unreadOnly,
            UUID requestedOrganizationId,
            Pageable pageable
    );

    long getUnreadCount();

    NotificationResponse markAsRead(UUID notificationId);

    NotificationResponse markAsUnread(UUID notificationId);

    int markAllAsRead();

    List<NotificationPreferenceResponse> getPreferences(UUID requestedOrganizationId);

    NotificationPreferenceResponse updatePreference(UpdateNotificationPreferenceRequest request);

    Notification emit(NotificationEmitRequest request);

    void notifyChargerOffline(Charger charger, String reason);

    void notifyChargerFault(Charger charger, String reason);

    void notifyConnectorFault(Connector connector, String reason);

    void notifySessionCompleted(ChargingSession session);

    void notifyIntegrationFailure(
            UUID organizationId,
            UUID siteId,
            UUID fleetId,
            UUID targetUserId,
            String requiredPermission,
            String referenceType,
            String referenceId,
            String title,
            String message
    );

    void scanOfflineChargers();
}
