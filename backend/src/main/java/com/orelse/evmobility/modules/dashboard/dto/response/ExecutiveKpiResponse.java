package com.orelse.evmobility.modules.dashboard.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExecutiveKpiResponse {

    private long totalSites;
    private long totalChargers;
    private long onlineChargers;
    private double chargerUptimePercentage;

    private long totalConnectors;
    private long availableConnectors;
    private long chargingConnectors;
    private long faultedConnectors;

    private long activeChargingSessions;
    private BigDecimal currentTotalPowerDrawKw;
    private BigDecimal totalEnergyDispensedTodayKwh;
    private BigDecimal totalRevenueCollected;

    private long totalFleets;
    private long totalVehicles;
}
