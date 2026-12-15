package com.orelse.evmobility.modules.discom.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "discom_integration_configs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiscomIntegrationConfig extends BaseEntity {

    @Column(name = "discom_id", nullable = false)
    private UUID discomId;
    @Builder.Default
    @Column(name = "adapter_type", nullable = false, length = 20)
    private String adapterType = "MANUAL";
    /** Name of an environment/secret-manager key. Never a secret value. */
    @Column(name = "credential_ref", length = 120)
    private String credentialRef;
    @Column(name = "notes", length = 500)
    private String notes;
    @Column(name = "credential_rotated_at")
    private Instant credentialRotatedAt;
}
