package com.orelse.evmobility.modules.notifications.entity;

import com.orelse.evmobility.common.BaseEntity;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationCategory;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationSeverity;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(
        name = "notification_preferences",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_notif_pref_org_category", columnNames = {"organization_id", "category"})
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationPreference extends BaseEntity {

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 40)
    private NotificationCategory category;

    @Builder.Default
    @Column(name = "enabled", nullable = false)
    private Boolean enabled = true;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "min_severity", nullable = false, length = 20)
    private NotificationSeverity minSeverity = NotificationSeverity.INFO;

    @Builder.Default
    @Column(name = "offline_threshold_seconds", nullable = false)
    private Integer offlineThresholdSeconds = 180;

    @Column(name = "updated_by")
    private UUID updatedBy;
}
