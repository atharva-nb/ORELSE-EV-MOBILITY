package com.orelse.evmobility.modules.sessions.dto.response;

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
public class NetworkEnergyConsumptionResponse {

    private BigDecimal totalEnergyConsumedKwh;
    private BigDecimal currentActivePowerDrawKw;
    private Long totalSessionsRecorded;
    private UUID siteId;
    private Instant startDate;
    private Instant endDate;
}
