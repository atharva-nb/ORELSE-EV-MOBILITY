package com.orelse.evmobility.modules.meterreadings.dto.response;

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
public class MeterReadingResponse {

    private Long id;
    private UUID sessionId;
    private UUID connectorId;
    private Instant recordedAt;
    private BigDecimal energyMeterKwh;
    private BigDecimal activePowerKw;
    private BigDecimal currentAmperage;
    private BigDecimal voltage;
    private BigDecimal socPercent;
}
