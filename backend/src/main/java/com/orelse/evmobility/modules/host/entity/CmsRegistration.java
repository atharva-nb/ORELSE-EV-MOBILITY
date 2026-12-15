package com.orelse.evmobility.modules.host.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cms_registrations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CmsRegistration extends BaseEntity {
    @Column(name = "application_id", nullable = false)
    private UUID applicationId;
    @Column(name = "charger_id", nullable = false)
    private UUID chargerId;
    @Column(name = "status", nullable = false)
    private String status;
    @Column(name = "verification_source", nullable = false)
    private String verificationSource;
    @Column(name = "heartbeat_verified_at")
    private Instant heartbeatVerifiedAt;
    @Column(name = "notes")
    private String notes;
    @Column(name = "updated_by", nullable = false)
    private UUID updatedBy;
}
