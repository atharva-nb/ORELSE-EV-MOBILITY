package com.orelse.evmobility.modules.sessions.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.common.AppConstants;
import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.sessions.dto.request.StartSessionRequest;
import com.orelse.evmobility.modules.sessions.dto.request.StopSessionRequest;
import com.orelse.evmobility.modules.sessions.dto.response.ChargingSessionResponse;
import com.orelse.evmobility.modules.sessions.dto.response.NetworkEnergyConsumptionResponse;
import com.orelse.evmobility.modules.sessions.dto.response.SessionEnergyResponse;
import com.orelse.evmobility.modules.sessions.dto.response.SessionSummaryResponse;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import com.orelse.evmobility.modules.sessions.service.ChargingSessionService;
import com.orelse.evmobility.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/sessions")
@RequiredArgsConstructor
@Tag(name = "Charging Sessions", description = "Endpoints for starting, monitoring, stopping, filtering, and auditing EV charging sessions and energy consumption")
public class ChargingSessionController {

    private final ChargingSessionService sessionService;

    @PostMapping("/start")
    @PreAuthorize("hasAuthority('SESSION_START')")
    @Operation(summary = "Initiate a new charging session on a selected connector via CMS")
    public ResponseEntity<ApiResponse<ChargingSessionResponse>> startSession(
            @Valid @RequestBody StartSessionRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        ChargingSessionResponse response = sessionService.startSession(request, currentUser);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Charging session initiated successfully", response));
    }

    @PostMapping("/{id}/stop")
    @PreAuthorize("hasAuthority('SESSION_STOP')")
    @Operation(summary = "Stop an active charging session and trigger Southbound invoice creation")
    public ResponseEntity<ApiResponse<ChargingSessionResponse>> stopSession(
            @PathVariable UUID id,
            @RequestBody(required = false) StopSessionRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        StopSessionRequest stopRequest = request != null ? request : new StopSessionRequest();
        ChargingSessionResponse response = sessionService.stopSession(id, stopRequest, currentUser);
        return ResponseEntity.ok(ApiResponse.success("Charging session stopped successfully", response));
    }

    @PostMapping("/{id}/unlock")
    @PreAuthorize("hasAuthority('SESSION_UNLOCK')")
    @Operation(summary = "Emergency unlock command for stuck connector via CMS")
    public ResponseEntity<ApiResponse<Void>> unlockConnector(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        sessionService.unlockConnector(id, currentUser);
        return ResponseEntity.ok(ApiResponse.message("Connector unlock signal dispatched to CMS"));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('SESSION_VIEW')")
    @Operation(summary = "Get detailed session information by ID")
    public ResponseEntity<ApiResponse<ChargingSessionResponse>> getSessionById(@PathVariable UUID id) {
        ChargingSessionResponse response = sessionService.getSessionById(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/{id}/energy")
    @PreAuthorize("hasAuthority('SESSION_VIEW')")
    @Operation(summary = "Get energy consumption metrics for a specific charging session")
    public ResponseEntity<ApiResponse<SessionEnergyResponse>> getSessionEnergy(@PathVariable UUID id) {
        SessionEnergyResponse response = sessionService.getSessionEnergyConsumption(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/energy-summary")
    @PreAuthorize("hasAuthority('SESSION_VIEW')")
    @Operation(summary = "Get cumulative network energy consumption filtered by site and date range")
    public ResponseEntity<ApiResponse<NetworkEnergyConsumptionResponse>> getNetworkEnergySummary(
            @RequestParam(required = false) UUID siteId,
            @RequestParam(required = false) Instant startDate,
            @RequestParam(required = false) Instant endDate) {
        NetworkEnergyConsumptionResponse response = sessionService.getNetworkEnergyConsumption(siteId, startDate, endDate);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/{id}/live")
    @PreAuthorize("hasAuthority('SESSION_VIEW')")
    @Operation(summary = "Get real-time live telemetry metrics (kW draw, SoC, elapsed time, estimated cost)")
    public ResponseEntity<ApiResponse<SessionSummaryResponse>> getSessionLiveSummary(@PathVariable UUID id) {
        SessionSummaryResponse response = sessionService.getSessionLiveSummary(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/active")
    @PreAuthorize("hasAuthority('SESSION_VIEW')")
    @Operation(summary = "List all currently active charging sessions across the network")
    public ResponseEntity<ApiResponse<List<ChargingSessionResponse>>> getActiveSessions() {
        List<ChargingSessionResponse> response = sessionService.getActiveSessions();
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('SESSION_VIEW')")
    @Operation(summary = "Search and filter charging session history by date, site, and status with pagination")
    public ResponseEntity<ApiResponse<PageResponse<ChargingSessionResponse>>> filterSessions(
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) UUID fleetId,
            @RequestParam(required = false) UUID siteId,
            @RequestParam(required = false) UUID chargerId,
            @RequestParam(required = false) UUID connectorId,
            @RequestParam(required = false) SessionStatus status,
            @RequestParam(required = false) Instant startDate,
            @RequestParam(required = false) Instant endDate,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_NUMBER) int page,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_SIZE) int size,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_BY) String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir) {

        Sort sort = sortDir.equalsIgnoreCase("asc") ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        PageResponse<ChargingSessionResponse> response = sessionService.filterSessions(
                userId, fleetId, siteId, chargerId, connectorId, status, startDate, endDate, pageable
        );
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
