package com.orelse.evmobility.modules.drivers.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "driver_profiles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DriverProfile extends com.orelse.evmobility.common.BaseEntity {
    @Column(name = "user_id", nullable = false, unique = true)
    private UUID userId;

    @Column(name = "default_vehicle_id")
    private UUID defaultVehicleId;

    @Column(name = "location_consent_at")
    private Instant locationConsentAt;
}
