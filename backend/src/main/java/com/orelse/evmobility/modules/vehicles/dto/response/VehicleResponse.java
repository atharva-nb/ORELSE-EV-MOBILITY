package com.orelse.evmobility.modules.vehicles.dto.response;

import com.orelse.evmobility.modules.vehicles.entity.enums.VehicleStatus;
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
public class VehicleResponse {

    private UUID id;
    private UUID fleetId;
    private String fleetCode;
    private String fleetName;
    private String licensePlate;
    private String vin;
    private String make;
    private String model;
    private BigDecimal batteryCapacityKwh;
    private String supportedConnectors;
    private String rfidTag;
    private VehicleStatus status;
    private Instant createdAt;
}
