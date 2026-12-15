package com.orelse.evmobility.modules.discom.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "utility_meter_readings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UtilityMeterReading extends BaseEntity {

    @Column(name = "meter_id", nullable = false)
    private UUID meterId;
    @Column(name = "reading_at", nullable = false)
    private Instant readingAt;
    @Column(name = "kwh", nullable = false, precision = 14, scale = 3)
    private BigDecimal kwh;
    @Column(name = "kvah", precision = 14, scale = 3)
    private BigDecimal kvah;
    @Column(name = "kvarh", precision = 14, scale = 3)
    private BigDecimal kvarh;
    @Column(name = "max_demand_kva", precision = 12, scale = 3)
    private BigDecimal maxDemandKva;
    @Column(name = "source", nullable = false, length = 10)
    private String source;
    @Builder.Default
    @Column(name = "verified", nullable = false)
    private Boolean verified = false;
    @Column(name = "entered_by")
    private UUID enteredBy;
}
