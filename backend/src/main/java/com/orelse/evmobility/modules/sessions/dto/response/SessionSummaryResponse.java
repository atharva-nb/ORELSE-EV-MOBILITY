package com.orelse.evmobility.modules.sessions.dto.response;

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
public class SessionSummaryResponse {

    private UUID sessionId;
    private String sessionCode;
    private String status;
    private BigDecimal currentPowerKw;
    private BigDecimal activePowerKw;
    private BigDecimal currentEnergyKwh;
    private BigDecimal energyDeliveredKwh;
    private BigDecimal currentSocPercent;
    private long durationSeconds;
    private long elapsedTimeSeconds;
    private BigDecimal estimatedCost;
    private String currency;
}
