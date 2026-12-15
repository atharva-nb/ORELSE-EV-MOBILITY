package com.orelse.evmobility.modules.host.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "host_milestones")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HostMilestone extends BaseEntity {
    @Column(name = "application_id", nullable = false)
    private UUID applicationId;
    @Column(name = "milestone_type", nullable = false)
    private String milestoneType;
    @Column(name = "mandatory", nullable = false)
    private Boolean mandatory;
    @Column(name = "status", nullable = false)
    private String status;
    @Column(name = "notes")
    private String notes;
    @Column(name = "updated_by")
    private UUID updatedBy;
    @Column(name = "completed_at")
    private Instant completedAt;
}
