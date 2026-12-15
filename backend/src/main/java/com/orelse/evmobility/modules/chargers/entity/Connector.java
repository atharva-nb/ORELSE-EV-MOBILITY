package com.orelse.evmobility.modules.chargers.entity;

import com.orelse.evmobility.common.BaseEntity;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorType;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "connectors", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"charger_id", "connector_index"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Connector extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "charger_id", nullable = false)
    private Charger charger;

    @Column(name = "connector_index", nullable = false)
    private Integer connectorIndex;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private ConnectorType type;

    @Column(name = "max_power_kw", nullable = false, precision = 8, scale = 2)
    private BigDecimal maxPowerKw;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_status", nullable = false)
    @Builder.Default
    private ConnectorStatus currentStatus = ConnectorStatus.AVAILABLE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tariff_reference_id")
    private TariffReference tariffReference;

    /** Timestamp of the CMS event that set current_status (CMS is the authority for live status). */
    @Column(name = "cms_status_at")
    private java.time.Instant cmsStatusAt;

    /** Operator maintenance block; never changes the CMS-reported status itself. */
    @Column(name = "ops_blocked", nullable = false)
    @Builder.Default
    private Boolean opsBlocked = false;

    @Column(name = "ops_block_reason", length = 500)
    private String opsBlockReason;
}
