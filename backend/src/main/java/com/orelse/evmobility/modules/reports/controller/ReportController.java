package com.orelse.evmobility.modules.reports.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.modules.reports.dto.request.ReportFilterRequest;
import com.orelse.evmobility.modules.reports.dto.response.ReportDataResponse;
import com.orelse.evmobility.modules.reports.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
@Tag(name = "Reports & Analytics", description = "Endpoints for generating operational energy audits, fleet utilization metrics, and financial summaries")
public class ReportController {

    private final ReportService reportService;

    @PostMapping("/energy")
    @PreAuthorize("hasAuthority('REPORT_VIEW')")
    @Operation(summary = "Generate energy consumption and dispenser utilization audit report")
    public ResponseEntity<ApiResponse<ReportDataResponse>> generateEnergyReport(
            @RequestBody(required = false) ReportFilterRequest request) {
        ReportFilterRequest filter = request != null ? request : new ReportFilterRequest();
        ReportDataResponse response = reportService.generateEnergyConsumptionReport(filter);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/fleets")
    @PreAuthorize("hasAuthority('REPORT_VIEW')")
    @Operation(summary = "Generate fleet charging, kWh consumption, and cost attribution report")
    public ResponseEntity<ApiResponse<ReportDataResponse>> generateFleetReport(
            @RequestBody(required = false) ReportFilterRequest request) {
        ReportFilterRequest filter = request != null ? request : new ReportFilterRequest();
        ReportDataResponse response = reportService.generateFleetUtilizationReport(filter);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/financial")
    @PreAuthorize("hasAuthority('REPORT_VIEW')")
    @Operation(summary = "Generate financial reconciliation audit report")
    public ResponseEntity<ApiResponse<ReportDataResponse>> generateFinancialReport(
            @RequestBody(required = false) ReportFilterRequest request) {
        ReportFilterRequest filter = request != null ? request : new ReportFilterRequest();
        ReportDataResponse response = reportService.generateFinancialAuditReport(filter);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
