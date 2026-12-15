package com.orelse.evmobility.modules.discom.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "utility_meters")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UtilityMeter extends BaseEntity {

    @Column(name = "connection_id", nullable = false)
    private UUID connectionId;
    @Column(name = "discom_id", nullable = false)
    private UUID discomId;
    @Column(name = "meter_number", nullable = false, length = 50)
    private String meterNumber;
    @Column(name = "meter_type_code", nullable = false, length = 50)
    private String meterTypeCode;
    @Column(name = "ct_ratio", length = 20)
    private String ctRatio;
    @Column(name = "pt_ratio", length = 20)
    private String ptRatio;
    @Builder.Default
    @Column(name = "multiplying_factor", nullable = false, precision = 10, scale = 4)
    private BigDecimal multiplyingFactor = BigDecimal.ONE;
    @Column(name = "installed_on")
    private LocalDate installedOn;
    @Column(name = "removed_on")
    private LocalDate removedOn;
}
