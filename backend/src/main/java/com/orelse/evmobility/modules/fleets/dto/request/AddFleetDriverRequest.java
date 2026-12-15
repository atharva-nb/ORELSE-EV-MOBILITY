package com.orelse.evmobility.modules.fleets.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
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
public class AddFleetDriverRequest {

    @NotNull(message = "User ID is required")
    private UUID userId;

    private String driverLicenseNumber;
    private String rfidTag;

    @PositiveOrZero(message = "Daily quota must be positive or zero")
    @Builder.Default
    private BigDecimal dailyChargingKwhQuota = new BigDecimal("100.00");
}
