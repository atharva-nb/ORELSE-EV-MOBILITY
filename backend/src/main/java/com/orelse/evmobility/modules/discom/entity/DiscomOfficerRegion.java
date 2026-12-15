package com.orelse.evmobility.modules.discom.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "discom_officer_regions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiscomOfficerRegion extends BaseEntity {

    @Column(name = "officer_id", nullable = false)
    private UUID officerId;
    @Column(name = "region_id", nullable = false)
    private UUID regionId;
}
