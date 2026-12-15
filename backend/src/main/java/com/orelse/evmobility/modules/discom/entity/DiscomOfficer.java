package com.orelse.evmobility.modules.discom.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "discom_officers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiscomOfficer extends BaseEntity {

    @Column(name = "user_id", nullable = false)
    private UUID userId;
    @Column(name = "discom_id", nullable = false)
    private UUID discomId;
    @Column(name = "designation", length = 120)
    private String designation;
    @Builder.Default
    @Column(name = "active", nullable = false)
    private Boolean active = true;
}
