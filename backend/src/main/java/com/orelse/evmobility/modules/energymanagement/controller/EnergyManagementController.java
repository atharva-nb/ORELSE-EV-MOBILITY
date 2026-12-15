package com.orelse.evmobility.modules.energymanagement.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.common.AppConstants;
import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.energymanagement.dto.response.GridCapacityResponse;
import com.orelse.evmobility.modules.energymanagement.dto.response.SiteEnergyUsageResponse;
import com.orelse.evmobility.modules.energymanagement.dto.response.SiteLoadSummaryResponse;
import com.orelse.evmobility.modules.energymanagement.service.EnergyManagementService;
import com.orelse.evmobility.modules.meterreadings.dto.response.MeterReadingResponse;
import com.orelse.evmobility.modules.reports.dto.request.ReportFilterRequest;
import com.orelse.evmobility.modules.reports.dto.response.ReportDataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/energy")
@RequiredArgsConstructor
@Tag(name = "Energy Management", description = "Endpoints for grid capacity monitoring, power draw balancing, energy consumption reports, and telemetry meter readings")
public class EnergyManagementController {

    private final EnergyManagementService energyManagementService;

    @GetMapping("/usage")
    @PreAuthorize("hasAuthority('ENERGY_VIEW')")
    @Operation(summary = "Filter energy usage metrics by site and date range with daily breakdown")
    public ResponseEntity<ApiResponse<SiteEnergyUsageResponse>> getSiteEnergyUsage(
            @RequestParam UUID siteId,
            @RequestParam(required = false) Instant startDate,
            @RequestParam(required = false) Instant endDate) {
        SiteEnergyUsageResponse response = energyManagementService.getSiteEnergyUsage(siteId, startDate, endDate);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/reports")
    @PreAuthorize("hasAuthority('REPORT_VIEW')")
    @Operation(summary = "Get aggregated energy consumption reports across network sites and fleets")
    public ResponseEntity<ApiResponse<ReportDataResponse>> getEnergyConsumptionReports(
            @RequestParam(required = false) UUID siteId,
            @RequestParam(required = false) UUID fleetId,
            @RequestParam(required = false) Instant startDate,
            @RequestParam(required = false) Instant endDate) {
        ReportFilterRequest filter = ReportFilterRequest.builder()
                .siteId(siteId)
                .fleetId(fleetId)
                .startDate(startDate)
                .endDate(endDate)
                .build();
        ReportDataResponse response = energyManagementService.getEnergyReport(filter);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/meter-readings")
    @PreAuthorize("hasAuthority('ENERGY_VIEW')")
    @Operation(summary = "Query raw meter readings and power telemetry with pagination and filters")
    public ResponseEntity<ApiResponse<PageResponse<MeterReadingResponse>>> getMeterReadings(
            @RequestParam(required = false) UUID sessionId,
            @RequestParam(required = false) UUID chargerId,
            @RequestParam(required = false) UUID connectorId,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_NUMBER) int page,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_SIZE) int size,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_BY) String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir) {

        Sort sort = sortDir.equalsIgnoreCase("asc") ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        PageResponse<MeterReadingResponse> response = energyManagementService.getMeterReadings(
                sessionId, chargerId, connectorId, pageable
        );
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/site/{siteId}")
    @PreAuthorize("hasAuthority('ENERGY_VIEW')")
    @Operation(summary = "Get real-time electrical power load and headroom for a specific charging site")
    public ResponseEntity<ApiResponse<SiteLoadSummaryResponse>> getSiteLoad(@PathVariable UUID siteId) {
        SiteLoadSummaryResponse response = energyManagementService.getSiteLoadSummary(siteId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('ENERGY_VIEW')")
    @Operation(summary = "Get total network grid capacity, active draw, and site load breakdown")
    public ResponseEntity<ApiResponse<GridCapacityResponse>> getNetworkGridOverview() {
        GridCapacityResponse response = energyManagementService.getNetworkGridCapacityOverview();
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
