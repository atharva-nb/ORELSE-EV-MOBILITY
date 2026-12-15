package com.orelse.evmobility.modules.discom.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "discom_regions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiscomRegion extends BaseEntity {

    @Column(name = "discom_id", nullable = false)
    private UUID discomId;
    @Column(name = "parent_id")
    private UUID parentId;
    @Column(name = "level", nullable = false, length = 20)
    private String level;
    @Column(name = "code", nullable = false, length = 40)
    private String code;
    @Column(name = "name", nullable = false, length = 200)
    private String name;
    @Builder.Default
    @Column(name = "active", nullable = false)
    private Boolean active = true;
}
