package com.orelse.evmobility.modules.vehicles.entity;

import com.orelse.evmobility.common.BaseEntity;
import com.orelse.evmobility.modules.fleets.entity.FleetVehicle;
import com.orelse.evmobility.modules.vehicles.entity.enums.VehicleStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "vehicles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Vehicle extends BaseEntity {

    @Column(name = "license_plate", nullable = false, unique = true)
    private String licensePlate;

    @Column(name = "vin", unique = true)
    private String vin;

    @Column(name = "make", nullable = false)
    private String make;

    @Column(name = "model", nullable = false)
    private String model;

    @Column(name = "battery_capacity_kwh", nullable = false, precision = 6, scale = 2)
    private BigDecimal batteryCapacityKwh;

    @Column(name = "supported_connectors", nullable = false)
    private String supportedConnectors;

    @Column(name = "rfid_tag", unique = true)
    private String rfidTag;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private VehicleStatus status = VehicleStatus.ACTIVE;

    @OneToMany(mappedBy = "vehicle")
    @Builder.Default
    private List<FleetVehicle> fleetVehicles = new ArrayList<>();

    /** Set for B2C driver-owned vehicles. */
    @Column(name = "owner_user_id")
    private java.util.UUID ownerUserId;
}
