package com.orelse.evmobility.modules.operations.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.modules.charging.service.SessionLifecycleService;
import com.orelse.evmobility.modules.operations.service.OperationsService;
import com.orelse.evmobility.modules.sessions.entity.SessionStatusHistory;
import com.orelse.evmobility.modules.sessions.mapper.ChargingSessionMapper;
import com.orelse.evmobility.modules.sessions.dto.response.ChargingSessionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/operations")
@RequiredArgsConstructor
@Tag(name = "Operations", description = "Live charging operations for the caller's permitted sites")
public class OperationsController {

    private final OperationsService operations;
    private final SessionLifecycleService lifecycle;
    private final ChargingSessionMapper mapper;

    public record ReconcileRequest(String outcome, BigDecimal stopMeterKwh, String note) { }

    @GetMapping("/live")
    @PreAuthorize("hasAuthority('LIVE_OPS_VIEW')")
    @Operation(summary = "Connector states, active sessions (live estimates) and today's completed sessions with Finance status")
    public ResponseEntity<ApiResponse<OperationsService.LiveView>> live() {
        return ResponseEntity.ok(ApiResponse.success(operations.live()));
    }

    @GetMapping("/energy-summary")
    @PreAuthorize("hasAuthority('ENERGY_VIEW')")
    @Operation(summary = "Completed-session energy by site and day for a period (IST dates)")
    public ResponseEntity<ApiResponse<OperationsService.EnergySummary>> energy(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate t = to != null ? to : LocalDate.now(OperationsService.IST);
        LocalDate f = from != null ? from : t.minusDays(6);
        return ResponseEntity.ok(ApiResponse.success(operations.energy(f, t)));
    }

    @GetMapping("/integrations")
    @PreAuthorize("hasAuthority('DASHBOARD_VIEW')")
    @Operation(summary = "CMS and Finance integration mode (SIMULATED/MOCK/LIVE) and link state")
    public ResponseEntity<ApiResponse<Map<String, OperationsService.Integration>>> integrations() {
        return ResponseEntity.ok(ApiResponse.success(Map.of("cms", operations.integration("CMS"), "finance", operations.integration("FINANCE"))));
    }

    @GetMapping("/sessions/{id}/history")
    @PreAuthorize("hasAuthority('SESSION_VIEW')")
    public ResponseEntity<ApiResponse<List<SessionStatusHistory>>> history(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(operations.history(id)));
    }

    @PostMapping("/sessions/{id}/reconcile")
    @PreAuthorize("hasAuthority('SESSION_RECONCILE')")
    @Operation(summary = "Resolve a NEEDS_RECONCILIATION session as COMPLETED (sends usage to Finance) or FAILED; note required")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<ApiResponse<ChargingSessionResponse>> reconcile(@PathVariable UUID id, @RequestBody ReconcileRequest r) {
        return ResponseEntity.ok(ApiResponse.success("Session reconciled",
                mapper.toResponse(lifecycle.reconcile(id, r.outcome(), r.stopMeterKwh(), r.note()))));
    }
}
