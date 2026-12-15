package com.orelse.evmobility.modules.chargers.dto.request;

import com.orelse.evmobility.modules.chargers.entity.enums.PowerType;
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
public class CreateChargerRequest {

    private UUID stationId;
    private UUID siteId;

    @NotBlank(message = "CMS Charger ID is required (e.g. CP-BLR-101)")
    private String cmsChargerId;

    private String serialNumber;
    private String vendor;
    private String model;
    private String firmwareVersion;

    @NotNull(message = "Maximum power output is required")
    @Positive(message = "Power output must be positive")
    private BigDecimal maxPowerOutputKw;

    @NotNull(message = "Power type is required (AC or DC)")
    private PowerType powerType;
}
