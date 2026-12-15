package com.orelse.evmobility.modules.chargers.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.modules.chargers.dto.request.CreateConnectorRequest;
import com.orelse.evmobility.modules.chargers.dto.response.ConnectorResponse;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import com.orelse.evmobility.modules.chargers.service.ConnectorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/connectors")
@RequiredArgsConstructor
@Tag(name = "Connectors", description = "Endpoints for connector registration, physical status inspection, and maintenance updates")
public class ConnectorController {

    private final ConnectorService connectorService;

    @PostMapping
    @PreAuthorize("hasAuthority('CHARGER_CREATE')")
    @Operation(summary = "Register a new connector under an existing charger")
    public ResponseEntity<ApiResponse<ConnectorResponse>> createConnector(@Valid @RequestBody CreateConnectorRequest request) {
        ConnectorResponse response = connectorService.createConnector(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Connector created successfully", response));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CHARGER_VIEW')")
    @Operation(summary = "Get connector details by ID")
    public ResponseEntity<ApiResponse<ConnectorResponse>> getConnectorById(@PathVariable UUID id) {
        ConnectorResponse response = connectorService.getConnectorById(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/charger/{chargerId}")
    @PreAuthorize("hasAuthority('CHARGER_VIEW')")
    @Operation(summary = "Get all connectors belonging to a specific charger")
    public ResponseEntity<ApiResponse<List<ConnectorResponse>>> getConnectorsByChargerId(@PathVariable UUID chargerId) {
        List<ConnectorResponse> response = connectorService.getConnectorsByChargerId(chargerId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    /**
     * Live connector status is owned by the CMS (V3 boundary). This endpoint no longer overwrites it and
     * always answers 409; operators use the maintenance block below, which never alters the CMS-reported status.
     */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('CHARGER_STATUS_UPDATE')")
    @Operation(summary = "Retired: live status comes only from the CMS (use ops-block)")
    public ResponseEntity<ApiResponse<Void>> updateConnectorStatus(@PathVariable UUID id, @RequestParam(required = false) ConnectorStatus status) {
        connectorService.updateConnectorStatus(id, status);
        return ResponseEntity.ok(ApiResponse.message("unreachable"));
    }

    @PostMapping("/{id}/ops-block")
    @PreAuthorize("hasAuthority('CHARGER_STATUS_UPDATE')")
    @Operation(summary = "Block a connector for maintenance (shown as UNAVAILABLE; CMS status untouched)")
    public ResponseEntity<ApiResponse<ConnectorResponse>> block(@PathVariable UUID id, @RequestBody java.util.Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.success("Connector blocked for maintenance",
                connectorService.setOpsBlock(id, true, body != null ? body.get("reason") : null)));
    }

    @DeleteMapping("/{id}/ops-block")
    @PreAuthorize("hasAuthority('CHARGER_STATUS_UPDATE')")
    @Operation(summary = "Remove a maintenance block")
    public ResponseEntity<ApiResponse<ConnectorResponse>> unblock(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Maintenance block removed", connectorService.setOpsBlock(id, false, null)));
    }
}
