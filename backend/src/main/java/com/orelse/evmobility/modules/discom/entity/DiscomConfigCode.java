package com.orelse.evmobility.modules.discom.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "discom_config_codes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiscomConfigCode extends BaseEntity {

    @Column(name = "discom_id", nullable = false)
    private UUID discomId;
    @Column(name = "code_type", nullable = false, length = 30)
    private String codeType;
    @Column(name = "code", nullable = false, length = 50)
    private String code;
    @Column(name = "label", nullable = false, length = 200)
    private String label;
    @Builder.Default
    @Column(name = "active", nullable = false)
    private Boolean active = true;
}
