package com.orelse.evmobility.modules.energymanagement.dto.response;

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
public class SiteLoadSummaryResponse {

    private UUID siteId;
    private String siteCode;
    private String siteName;
    private BigDecimal totalGridCapacityKw;
    private BigDecimal currentLoadKw;
    private BigDecimal availableHeadroomKw;
    private double loadPercentage;
    private int totalChargers;
    private int activeChargingSessions;
}
