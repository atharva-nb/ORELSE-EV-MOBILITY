package com.orelse.evmobility.integration.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CmsMeterValuePayload {

    @NotBlank(message = "CMS Charger ID is required")
    private String cmsChargerId;

    @NotNull(message = "Connector index is required")
    private Integer connectorIndex;

    private String cmsTransactionId;

    @NotNull(message = "Timestamp is required")
    @Builder.Default
    private Instant timestamp = Instant.now();

    @NotNull(message = "Cumulative energy (kWh) is required")
    private BigDecimal energyMeterKwh;

    @NotNull(message = "Active power draw (kW) is required")
    private BigDecimal activePowerKw;

    private BigDecimal currentAmperage;
    private BigDecimal voltage;
    private BigDecimal socPercent;
}
