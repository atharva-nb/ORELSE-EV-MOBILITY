package com.orelse.evmobility.modules.fleets.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FleetVehicleResponse {

    private UUID id;
    private UUID fleetId;
    private String fleetCode;
    private UUID vehicleId;
    private String licensePlate;
    private String vin;
    private String make;
    private String model;
    private BigDecimal batteryCapacityKwh;
    private String supportedConnectors;
    private BigDecimal dailyChargingKwhQuota;
    private Boolean isActive;
    private Instant assignedAt;
    private Instant unassignedAt;
    private String notes;
}
