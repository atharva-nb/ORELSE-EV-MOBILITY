package com.orelse.evmobility.modules.drivers.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "driver_auth_tokens")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DriverAuthToken extends com.orelse.evmobility.common.BaseEntity {
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "token_type", nullable = false, length = 10)
    private String tokenType;

    @Column(name = "cms_id_tag", nullable = false, unique = true, length = 64)
    private String cmsIdTag;

    @Column(name = "status", nullable = false, length = 20)
    private String status;
}
