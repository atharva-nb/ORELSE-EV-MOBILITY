package com.orelse.evmobility.modules.notifications.dto.response;

import com.orelse.evmobility.modules.notifications.entity.enums.NotificationCategory;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationSeverity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationResponse {
    private UUID id;
    private UUID organizationId;
    private UUID siteId;
    private UUID fleetId;
    private UUID targetUserId;
    private NotificationCategory category;
    private NotificationSeverity severity;
    private String title;
    private String message;
    private String referenceType;
    private String referenceId;
    private String requiredPermission;
    private boolean read;
    private Instant readAt;
    private Instant createdAt;
}
