package com.orelse.evmobility.modules.fleets.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.common.AppConstants;
import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.fleets.dto.request.AddFleetDriverRequest;
import com.orelse.evmobility.modules.fleets.dto.request.AssignFleetVehicleRequest;
import com.orelse.evmobility.modules.fleets.dto.request.CreateFleetRequest;
import com.orelse.evmobility.modules.fleets.dto.request.UpdateFleetRequest;
import com.orelse.evmobility.modules.fleets.dto.response.FleetDriverResponse;
import com.orelse.evmobility.modules.fleets.dto.response.FleetResponse;
import com.orelse.evmobility.modules.fleets.dto.response.FleetUtilizationResponse;
import com.orelse.evmobility.modules.fleets.dto.response.FleetVehicleResponse;
import com.orelse.evmobility.modules.fleets.entity.enums.FleetStatus;
import com.orelse.evmobility.modules.fleets.service.FleetService;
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
@RequestMapping("/api/v1/fleets")
@RequiredArgsConstructor
@Tag(name = "Fleets & B2B Operations", description = "Endpoints for managing corporate EV fleet accounts, credit limits, vehicle allocations, and utilization metrics")
public class FleetController {

    private final FleetService fleetService;

    @PostMapping
    @PreAuthorize("hasAuthority('FLEET_CREATE')")
    @Operation(summary = "Onboard a new B2B fleet account")
    public ResponseEntity<ApiResponse<FleetResponse>> createFleet(@Valid @RequestBody CreateFleetRequest request) {
        FleetResponse response = fleetService.createFleet(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Fleet registered successfully", response));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('FLEET_VIEW')")
    @Operation(summary = "Get fleet account details by ID")
    public ResponseEntity<ApiResponse<FleetResponse>> getFleetById(@PathVariable UUID id) {
        FleetResponse response = fleetService.getFleetById(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/code/{fleetCode}")
    @PreAuthorize("hasAuthority('FLEET_VIEW')")
    @Operation(summary = "Get fleet account details by fleet code")
    public ResponseEntity<ApiResponse<FleetResponse>> getFleetByCode(@PathVariable String fleetCode) {
        FleetResponse response = fleetService.getFleetByCode(fleetCode);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('FLEET_VIEW')")
    @Operation(summary = "Search and filter fleets with pagination")
    public ResponseEntity<ApiResponse<PageResponse<FleetResponse>>> searchFleets(
            @RequestParam(required = false) FleetStatus status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_NUMBER) int page,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_SIZE) int size,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_BY) String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir) {

        Sort sort = sortDir.equalsIgnoreCase("asc") ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        PageResponse<FleetResponse> response = fleetService.searchFleets(status, query, pageable);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('FLEET_UPDATE')")
    @Operation(summary = "Update fleet profile, credit limits, or billing model")
    public ResponseEntity<ApiResponse<FleetResponse>> updateFleet(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateFleetRequest request) {
        FleetResponse response = fleetService.updateFleet(id, request);
        return ResponseEntity.ok(ApiResponse.success("Fleet updated successfully", response));
    }

    @PostMapping("/{id}/vehicles")
    @PreAuthorize("hasAuthority('FLEET_ASSIGN')")
    @Operation(summary = "Assign an EV vehicle to a fleet account with charging quotas")
    public ResponseEntity<ApiResponse<FleetVehicleResponse>> assignVehicle(
            @PathVariable UUID id,
            @Valid @RequestBody AssignFleetVehicleRequest request) {
        FleetVehicleResponse response = fleetService.assignVehicleToFleet(id, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Vehicle assigned to fleet successfully", response));
    }

    @DeleteMapping("/{id}/vehicles/{vehicleId}")
    @PreAuthorize("hasAuthority('FLEET_ASSIGN')")
    @Operation(summary = "Unassign a vehicle from a fleet account")
    public ResponseEntity<ApiResponse<Void>> unassignVehicle(
            @PathVariable UUID id,
            @PathVariable UUID vehicleId) {
        fleetService.unassignVehicleFromFleet(id, vehicleId);
        return ResponseEntity.ok(ApiResponse.message("Vehicle unassigned from fleet successfully"));
    }

    @GetMapping("/{id}/vehicles")
    @PreAuthorize("hasAuthority('FLEET_VIEW')")
    @Operation(summary = "List all vehicles actively assigned to a fleet")
    public ResponseEntity<ApiResponse<List<FleetVehicleResponse>>> getFleetVehicles(@PathVariable UUID id) {
        List<FleetVehicleResponse> response = fleetService.getFleetAssignedVehicles(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/{id}/utilization")
    @PreAuthorize("hasAuthority('FLEET_VIEW')")
    @Operation(summary = "Get comprehensive fleet utilization, quota consumption, and credit status")
    public ResponseEntity<ApiResponse<FleetUtilizationResponse>> getFleetUtilization(@PathVariable UUID id) {
        FleetUtilizationResponse response = fleetService.getFleetUtilization(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/{id}/drivers")
    @PreAuthorize("hasAuthority('FLEET_ASSIGN')")
    @Operation(summary = "Assign a driver to a fleet account with charging quotas")
    public ResponseEntity<ApiResponse<FleetDriverResponse>> addDriver(
            @PathVariable UUID id,
            @Valid @RequestBody AddFleetDriverRequest request) {
        FleetDriverResponse response = fleetService.addDriverToFleet(id, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Driver assigned to fleet successfully", response));
    }

    @GetMapping("/{id}/drivers")
    @PreAuthorize("hasAuthority('FLEET_VIEW')")
    @Operation(summary = "List all drivers belonging to a fleet account")
    public ResponseEntity<ApiResponse<List<FleetDriverResponse>>> getFleetDrivers(@PathVariable UUID id) {
        List<FleetDriverResponse> response = fleetService.getFleetDrivers(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
