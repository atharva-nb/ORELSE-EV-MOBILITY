package com.orelse.evmobility.modules.vehicles.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.common.AppConstants;
import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.vehicles.dto.request.CreateVehicleRequest;
import com.orelse.evmobility.modules.vehicles.dto.request.UpdateVehicleRequest;
import com.orelse.evmobility.modules.vehicles.dto.response.VehicleResponse;
import com.orelse.evmobility.modules.vehicles.entity.enums.VehicleStatus;
import com.orelse.evmobility.modules.vehicles.service.VehicleService;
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
@RequestMapping("/api/v1/vehicles")
@RequiredArgsConstructor
@Tag(name = "Vehicles", description = "Endpoints for vehicle fleet assignment, connector compatibility check, and RFID tag pairing")
public class VehicleController {

    private final VehicleService vehicleService;

    @PostMapping
    @PreAuthorize("hasAuthority('VEHICLE_CREATE')")
    @Operation(summary = "Register a new vehicle")
    public ResponseEntity<ApiResponse<VehicleResponse>> createVehicle(@Valid @RequestBody CreateVehicleRequest request) {
        VehicleResponse response = vehicleService.createVehicle(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Vehicle registered successfully", response));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('VEHICLE_VIEW')")
    @Operation(summary = "Get vehicle details by ID")
    public ResponseEntity<ApiResponse<VehicleResponse>> getVehicleById(@PathVariable UUID id) {
        VehicleResponse response = vehicleService.getVehicleById(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/plate/{licensePlate}")
    @PreAuthorize("hasAuthority('VEHICLE_VIEW')")
    @Operation(summary = "Get vehicle details by license plate")
    public ResponseEntity<ApiResponse<VehicleResponse>> getVehicleByPlate(@PathVariable String licensePlate) {
        VehicleResponse response = vehicleService.getVehicleByPlate(licensePlate);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/fleet/{fleetId}")
    @PreAuthorize("hasAuthority('VEHICLE_VIEW')")
    @Operation(summary = "List all vehicles owned by a specific fleet")
    public ResponseEntity<ApiResponse<List<VehicleResponse>>> getVehiclesByFleet(@PathVariable UUID fleetId) {
        List<VehicleResponse> response = vehicleService.getVehiclesByFleetId(fleetId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('VEHICLE_VIEW')")
    @Operation(summary = "Filter vehicles by fleet and status with pagination")
    public ResponseEntity<ApiResponse<PageResponse<VehicleResponse>>> filterVehicles(
            @RequestParam(required = false) UUID fleetId,
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_NUMBER) int page,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_SIZE) int size,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_BY) String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir) {

        Sort sort = sortDir.equalsIgnoreCase("asc") ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        PageResponse<VehicleResponse> response = vehicleService.filterVehicles(fleetId, status, query, pageable);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('VEHICLE_UPDATE')")
    @Operation(summary = "Update vehicle details")
    public ResponseEntity<ApiResponse<VehicleResponse>> updateVehicle(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateVehicleRequest request) {
        VehicleResponse response = vehicleService.updateVehicle(id, request);
        return ResponseEntity.ok(ApiResponse.success("Vehicle updated successfully", response));
    }
}
