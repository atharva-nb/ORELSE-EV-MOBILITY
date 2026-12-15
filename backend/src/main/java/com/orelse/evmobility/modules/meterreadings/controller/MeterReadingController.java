package com.orelse.evmobility.modules.meterreadings.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.common.AppConstants;
import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.meterreadings.dto.request.IngestMeterReadingRequest;
import com.orelse.evmobility.modules.meterreadings.dto.response.MeterReadingResponse;
import com.orelse.evmobility.modules.meterreadings.service.MeterReadingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/meter-readings")
@RequiredArgsConstructor
@Tag(name = "Meter Readings & Telemetry", description = "Endpoints for streaming, ingestion, and querying high-frequency energy and power telemetry")
public class MeterReadingController {

    private final MeterReadingService meterReadingService;

    @PostMapping
    @PreAuthorize("hasAuthority('METER_READING_INGEST')")
    @Operation(summary = "Ingest a new meter reading packet from CMS or charger")
    public ResponseEntity<ApiResponse<MeterReadingResponse>> ingestMeterReading(
            @Valid @RequestBody IngestMeterReadingRequest request) {
        MeterReadingResponse response = meterReadingService.ingestMeterReading(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Meter reading ingested successfully", response));
    }

    @GetMapping("/session/{sessionId}")
    @PreAuthorize("hasAuthority('ENERGY_VIEW')")
    @Operation(summary = "Get complete time-series telemetry curve for a charging session")
    public ResponseEntity<ApiResponse<List<MeterReadingResponse>>> getSessionTelemetry(
            @PathVariable UUID sessionId) {
        List<MeterReadingResponse> response = meterReadingService.getSessionTelemetryHistory(sessionId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/session/{sessionId}/paged")
    @PreAuthorize("hasAuthority('ENERGY_VIEW')")
    @Operation(summary = "Get paginated meter readings for a session")
    public ResponseEntity<ApiResponse<PageResponse<MeterReadingResponse>>> getPagedTelemetry(
            @PathVariable UUID sessionId,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_NUMBER) int page,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_SIZE) int size) {
        Pageable pageable = PageRequest.of(page, size);
        PageResponse<MeterReadingResponse> response = meterReadingService.getPagedSessionTelemetry(sessionId, pageable);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/session/{sessionId}/latest")
    @PreAuthorize("hasAuthority('ENERGY_VIEW')")
    @Operation(summary = "Get the latest recorded telemetry snapshot for an active session")
    public ResponseEntity<ApiResponse<MeterReadingResponse>> getLatestTelemetry(
            @PathVariable UUID sessionId) {
        MeterReadingResponse response = meterReadingService.getLatestTelemetry(sessionId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
