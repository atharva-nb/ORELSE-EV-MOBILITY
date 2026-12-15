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
public class NotificationPreferenceResponse {
    private UUID id;
    private UUID organizationId;
    private NotificationCategory category;
    private boolean enabled;
    private NotificationSeverity minSeverity;
    private Integer offlineThresholdSeconds;
    private Instant updatedAt;
}
