package com.orelse.evmobility.modules.meterreadings.dto.request;

import jakarta.validation.constraints.NotNull;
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
public class IngestMeterReadingRequest {

    @NotNull(message = "Session ID is required")
    private UUID sessionId;

    @NotNull(message = "Connector ID is required")
    private UUID connectorId;

    @Builder.Default
    private Instant recordedAt = Instant.now();

    @NotNull(message = "Cumulative energy meter reading (kWh) is required")
    private BigDecimal energyMeterKwh;

    @NotNull(message = "Active power draw (kW) is required")
    private BigDecimal activePowerKw;

    private BigDecimal currentAmperage;
    private BigDecimal voltage;
    private BigDecimal socPercent;
}
