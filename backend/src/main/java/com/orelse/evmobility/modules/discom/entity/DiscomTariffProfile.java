package com.orelse.evmobility.modules.discom.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "discom_tariff_profiles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiscomTariffProfile extends BaseEntity {

    @Column(name = "discom_id", nullable = false)
    private UUID discomId;
    @Column(name = "category_code", nullable = false, length = 50)
    private String categoryCode;
    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;
    @Column(name = "effective_to")
    private LocalDate effectiveTo;
    /** Charge components as entered from the tariff order (JSON object, stored as text). Reference only. */
    @Column(name = "components", nullable = false, columnDefinition = "TEXT")
    private String components;
    @Column(name = "source_reference", nullable = false)
    private String sourceReference;
    @Column(name = "approved_by_user_id")
    private UUID approvedByUserId;
}
