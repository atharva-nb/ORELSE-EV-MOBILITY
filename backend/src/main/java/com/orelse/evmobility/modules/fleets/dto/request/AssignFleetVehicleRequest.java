package com.orelse.evmobility.modules.fleets.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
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
public class AssignFleetVehicleRequest {

    @NotNull(message = "Vehicle ID is required")
    private UUID vehicleId;

    @DecimalMin(value = "0.0", inclusive = false, message = "Daily charging kWh quota must be positive")
    @Builder.Default
    private BigDecimal dailyChargingKwhQuota = new BigDecimal("120.00");

    private String notes;
}
