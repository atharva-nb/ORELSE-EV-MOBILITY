package com.orelse.evmobility.modules.notifications.dto.request;

import com.orelse.evmobility.modules.notifications.entity.enums.NotificationCategory;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationSeverity;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateNotificationPreferenceRequest {

    private UUID organizationId;

    @NotNull(message = "Notification category is required")
    private NotificationCategory category;

    @NotNull(message = "Enabled flag is required")
    private Boolean enabled;

    @NotNull(message = "Minimum severity is required")
    private NotificationSeverity minSeverity;

    @NotNull(message = "Offline threshold seconds is required")
    @Min(value = 30, message = "Offline threshold must be at least 30 seconds")
    @Max(value = 86400, message = "Offline threshold cannot exceed 86400 seconds")
    private Integer offlineThresholdSeconds;
}
