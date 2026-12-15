package com.orelse.evmobility.modules.vehicles.dto.request;

import com.orelse.evmobility.modules.vehicles.entity.enums.VehicleStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateVehicleRequest {

    private UUID fleetId;
    private String make;
    private String model;
    private BigDecimal batteryCapacityKwh;
    private String supportedConnectors;
    private String rfidTag;
    private VehicleStatus status;
}
