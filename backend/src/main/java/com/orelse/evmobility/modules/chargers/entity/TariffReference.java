package com.orelse.evmobility.modules.chargers.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "tariff_references")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TariffReference extends BaseEntity {

    @Column(name = "tariff_code", nullable = false, unique = true)
    private String tariffCode;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "currency", nullable = false, length = 3)
    @Builder.Default
    private String currency = "INR";

    @Column(name = "energy_rate_per_kwh", nullable = false, precision = 10, scale = 2)
    private BigDecimal energyRatePerKwh;

    @Column(name = "idle_fee_per_minute", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal idleFeePerMinute = BigDecimal.ZERO;

    @Column(name = "grace_period_mins", nullable = false)
    @Builder.Default
    private Integer gracePeriodMins = 15;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "valid_from")
    private java.time.Instant validFrom;

    @Column(name = "valid_to")
    private java.time.Instant validTo;
}
