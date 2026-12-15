package com.orelse.evmobility.modules.dashboard.dto.response;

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
public class DashboardSummaryResponse {

    private long totalSites;
    private long totalChargers;
    private long onlineChargers;
    private long offlineChargers;
    private double chargerUptimePercentage;
    private long activeChargingSessions;
    private BigDecimal totalEnergyConsumptionKwh;
    private BigDecimal currentTotalPowerDrawKw;
    private BigDecimal todayRevenue;
    private List<RecentChargingActivityResponse> recentChargingActivity;
}
