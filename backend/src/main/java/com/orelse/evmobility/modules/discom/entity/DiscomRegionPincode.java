package com.orelse.evmobility.modules.discom.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "discom_region_pincodes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiscomRegionPincode extends BaseEntity {

    @Column(name = "region_id", nullable = false)
    private UUID regionId;
    @Column(name = "pincode", nullable = false, length = 6)
    private String pincode;
}
