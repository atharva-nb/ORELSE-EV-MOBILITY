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
public class SessionEnergyResponse {

    private UUID sessionId;
    private String sessionCode;
    private String cmsSessionReference;
    private UUID siteId;
    private String siteName;
    private String chargerCmsId;
    private Integer connectorIndex;
    private String connectorType;
    private BigDecimal startMeterKwh;
    private BigDecimal stopMeterKwh;
    private BigDecimal totalEnergyKwh;
    private BigDecimal peakPowerKw;
    private Long durationMinutes;
    private BigDecimal initialSocPercent;
    private BigDecimal finalSocPercent;
    private String status;
    private Instant startTime;
    private Instant stopTime;
}
