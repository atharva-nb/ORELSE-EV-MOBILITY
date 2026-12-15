package com.orelse.evmobility.modules.fleets.entity;

import com.orelse.evmobility.common.BaseEntity;
import com.orelse.evmobility.modules.auth.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "fleet_drivers", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"fleet_id", "user_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FleetDriver extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fleet_id", nullable = false)
    private Fleet fleet;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "driver_license_number")
    private String driverLicenseNumber;

    @Column(name = "rfid_tag", unique = true)
    private String rfidTag;

    @Column(name = "daily_charging_kwh_quota", precision = 8, scale = 2)
    @Builder.Default
    private BigDecimal dailyChargingKwhQuota = new BigDecimal("100.00");

    @Column(name = "status", nullable = false)
    @Builder.Default
    private String status = "ACTIVE";
}
