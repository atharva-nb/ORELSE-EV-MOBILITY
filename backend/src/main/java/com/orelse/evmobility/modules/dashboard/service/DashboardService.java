package com.orelse.evmobility.modules.dashboard.service;

import com.orelse.evmobility.modules.dashboard.dto.response.ChargerStatusSummaryResponse;
import com.orelse.evmobility.modules.dashboard.dto.response.DashboardSummaryResponse;
import com.orelse.evmobility.modules.dashboard.dto.response.ExecutiveKpiResponse;
import com.orelse.evmobility.modules.dashboard.dto.response.RecentChargingActivityResponse;
import com.orelse.evmobility.modules.dashboard.dto.response.StationOccupancyResponse;

import java.math.BigDecimal;
import java.util.List;

public interface DashboardService {

    ExecutiveKpiResponse getExecutiveKpis();

    List<StationOccupancyResponse> getStationOccupancyBreakdown();

    DashboardSummaryResponse getDashboardSummary();

    long getTotalSites();

    long getTotalChargers();

    ChargerStatusSummaryResponse getChargerStatusSummary();

    long getActiveChargingSessionsCount();

    BigDecimal getTotalEnergyConsumptionKwh();

    List<RecentChargingActivityResponse> getRecentChargingActivity();
}
