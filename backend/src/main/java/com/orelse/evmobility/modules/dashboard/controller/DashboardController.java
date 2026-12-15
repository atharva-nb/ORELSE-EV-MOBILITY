package com.orelse.evmobility.modules.dashboard.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.modules.dashboard.dto.response.*;
import com.orelse.evmobility.modules.dashboard.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
@Tag(name = "Dashboard", description = "Endpoints for network KPIs, charger counts, active sessions, energy consumption, and recent activity")
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('DASHBOARD_VIEW')")
    @Operation(summary = "Get comprehensive operational dashboard summary (Sites, chargers, online/offline, active sessions, energy, recent activity)")
    public ResponseEntity<ApiResponse<DashboardSummaryResponse>> getDashboardSummary() {
        DashboardSummaryResponse response = dashboardService.getDashboardSummary();
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/sites-count")
    @PreAuthorize("hasAuthority('DASHBOARD_VIEW')")
    @Operation(summary = "Get total count of EV charging sites")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getTotalSites() {
        long count = dashboardService.getTotalSites();
        return ResponseEntity.ok(ApiResponse.success(Map.of("totalSites", count)));
    }

    @GetMapping("/chargers-count")
    @PreAuthorize("hasAuthority('DASHBOARD_VIEW')")
    @Operation(summary = "Get total count of installed chargers")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getTotalChargers() {
        long count = dashboardService.getTotalChargers();
        return ResponseEntity.ok(ApiResponse.success(Map.of("totalChargers", count)));
    }

    @GetMapping("/chargers-status")
    @PreAuthorize("hasAuthority('DASHBOARD_VIEW')")
    @Operation(summary = "Get online vs offline charger breakdown and network uptime percentage")
    public ResponseEntity<ApiResponse<ChargerStatusSummaryResponse>> getChargersStatus() {
        ChargerStatusSummaryResponse response = dashboardService.getChargerStatusSummary();
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/active-sessions")
    @PreAuthorize("hasAuthority('DASHBOARD_VIEW')")
    @Operation(summary = "Get count of currently active charging sessions")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getActiveSessionsCount() {
        long count = dashboardService.getActiveChargingSessionsCount();
        return ResponseEntity.ok(ApiResponse.success(Map.of("activeChargingSessions", count)));
    }

    @GetMapping("/total-energy")
    @PreAuthorize("hasAuthority('DASHBOARD_VIEW')")
    @Operation(summary = "Get cumulative network energy consumption (kWh)")
    public ResponseEntity<ApiResponse<Map<String, BigDecimal>>> getTotalEnergyConsumption() {
        BigDecimal energy = dashboardService.getTotalEnergyConsumptionKwh();
        return ResponseEntity.ok(ApiResponse.success(Map.of("totalEnergyConsumptionKwh", energy)));
    }

    @GetMapping("/recent-activity")
    @PreAuthorize("hasAuthority('DASHBOARD_VIEW')")
    @Operation(summary = "Get recent charging activity stream across the network")
    public ResponseEntity<ApiResponse<List<RecentChargingActivityResponse>>> getRecentChargingActivity() {
        List<RecentChargingActivityResponse> response = dashboardService.getRecentChargingActivity();
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/kpis")
    @PreAuthorize("hasAuthority('DASHBOARD_VIEW')")
    @Operation(summary = "Get executive dashboard KPIs (Uptime %, active power, revenue, sessions)")
    public ResponseEntity<ApiResponse<ExecutiveKpiResponse>> getExecutiveKpis() {
        ExecutiveKpiResponse response = dashboardService.getExecutiveKpis();
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/occupancy")
    @PreAuthorize("hasAuthority('DASHBOARD_VIEW')")
    @Operation(summary = "Get station occupancy rates and connector availability breakdowns")
    public ResponseEntity<ApiResponse<List<StationOccupancyResponse>>> getOccupancyBreakdown() {
        List<StationOccupancyResponse> response = dashboardService.getStationOccupancyBreakdown();
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
