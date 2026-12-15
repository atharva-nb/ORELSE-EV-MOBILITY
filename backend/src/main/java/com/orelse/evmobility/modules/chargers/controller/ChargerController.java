package com.orelse.evmobility.modules.chargers.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.common.AppConstants;
import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.chargers.dto.request.CreateChargerRequest;
import com.orelse.evmobility.modules.chargers.dto.request.UpdateChargerRequest;
import com.orelse.evmobility.modules.chargers.dto.response.ChargerResponse;
import com.orelse.evmobility.modules.chargers.dto.response.ChargerStatusResponse;
import com.orelse.evmobility.modules.chargers.entity.enums.ChargerStatus;
import com.orelse.evmobility.modules.chargers.service.ChargerService;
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
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/chargers")
@RequiredArgsConstructor
@Tag(name = "Chargers (EVSE)", description = "Endpoints for managing EV charging hardware, status synchronization, and hardware specifications")
public class ChargerController {

    private final ChargerService chargerService;

    @PostMapping
    @PreAuthorize("hasAuthority('CHARGER_CREATE')")
    @Operation(summary = "Register a new EV charger in the system")
    public ResponseEntity<ApiResponse<ChargerResponse>> createCharger(@Valid @RequestBody CreateChargerRequest request) {
        ChargerResponse response = chargerService.createCharger(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Charger registered successfully", response));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CHARGER_VIEW')")
    @Operation(summary = "Get charger details by unique ID")
    public ResponseEntity<ApiResponse<ChargerResponse>> getChargerById(@PathVariable UUID id) {
        ChargerResponse response = chargerService.getChargerById(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/{id}/status")
    @PreAuthorize("hasAuthority('CHARGER_VIEW')")
    @Operation(summary = "Get detailed real-time connectivity status, heartbeat, and connector states of a charger")
    public ResponseEntity<ApiResponse<ChargerStatusResponse>> getChargerStatus(@PathVariable UUID id) {
        ChargerStatusResponse response = chargerService.getChargerStatus(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/cms/{cmsChargerId}")
    @PreAuthorize("hasAuthority('CHARGER_VIEW')")
    @Operation(summary = "Get charger details by CMS identifier")
    public ResponseEntity<ApiResponse<ChargerResponse>> getChargerByCmsId(@PathVariable String cmsChargerId) {
        ChargerResponse response = chargerService.getChargerByCmsId(cmsChargerId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CHARGER_VIEW')")
    @Operation(summary = "Filter chargers by site and connectivity status with pagination")
    public ResponseEntity<ApiResponse<PageResponse<ChargerResponse>>> filterChargers(
            @RequestParam(required = false) UUID siteId,
            @RequestParam(required = false) ChargerStatus status,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_NUMBER) int page,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_SIZE) int size,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_BY) String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir) {

        Sort sort = sortDir.equalsIgnoreCase("asc") ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        PageResponse<ChargerResponse> response = chargerService.filterChargers(siteId, status, pageable);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/site/{siteId}")
    @PreAuthorize("hasAuthority('CHARGER_VIEW')")
    @Operation(summary = "Get all chargers associated with a specific charging site")
    public ResponseEntity<ApiResponse<List<ChargerResponse>>> getChargersBySiteId(@PathVariable UUID siteId) {
        List<ChargerResponse> response = chargerService.getChargersBySiteId(siteId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CHARGER_UPDATE')")
    @Operation(summary = "Update charger configuration")
    public ResponseEntity<ApiResponse<ChargerResponse>> updateCharger(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateChargerRequest request) {
        ChargerResponse response = chargerService.updateCharger(id, request);
        return ResponseEntity.ok(ApiResponse.success("Charger updated successfully", response));
    }
}
