package com.orelse.evmobility.modules.host.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "host_applications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HostApplication extends BaseEntity {
    @Column(name = "application_number", nullable = false)
    private String applicationNumber;
    @Column(name = "property_id", nullable = false)
    private UUID propertyId;
    @Column(name = "host_profile_id", nullable = false)
    private UUID hostProfileId;
    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
    @Column(name = "previous_application_id")
    private UUID previousApplicationId;
    @Column(name = "status", nullable = false)
    @Builder.Default
    private String status = "DRAFT";
    @Column(name = "submitted_at")
    private Instant submittedAt;
    @Column(name = "decided_at")
    private Instant decidedAt;
    @Column(name = "closed_reason")
    private String closedReason;
    @Column(name = "activated_at")
    private Instant activatedAt;
    @Column(name = "activated_by")
    private UUID activatedBy;
    @Column(name = "created_by", nullable = false)
    private UUID createdBy;
}
