package com.orelse.evmobility.modules.energymanagement.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GridCapacityResponse {

    private BigDecimal totalGridCapacityKw;
    private BigDecimal totalActivePowerDrawKw;
    private BigDecimal totalAvailableHeadroomKw;
    private double overallUtilizationPercentage;
    private List<SiteLoadSummaryResponse> siteLoads;

    private BigDecimal totalNetworkGridCapacityKw;
    private BigDecimal currentTotalNetworkDrawKw;
    private BigDecimal totalAvailableNetworkHeadroomKw;
    private double overallLoadPercentage;
    private List<SiteLoadSummaryResponse> siteBreakdowns;
}
