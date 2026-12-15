package com.orelse.evmobility.modules.vehicles.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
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
public class CreateVehicleRequest {

    private UUID fleetId;

    @NotBlank(message = "License plate is required")
    private String licensePlate;

    @NotBlank(message = "VIN is required")
    private String vin;

    @NotBlank(message = "Make is required")
    private String make;

    @NotBlank(message = "Model is required")
    private String model;

    @NotNull(message = "Battery capacity (kWh) is required")
    @Positive(message = "Battery capacity must be positive")
    private BigDecimal batteryCapacityKwh;

    @NotBlank(message = "Supported connectors list is required (e.g. CCS2,TYPE_2)")
    private String supportedConnectors;

    private String rfidTag;
}
