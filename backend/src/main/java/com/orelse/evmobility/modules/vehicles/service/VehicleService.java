package com.orelse.evmobility.modules.vehicles.service;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.vehicles.dto.request.CreateVehicleRequest;
import com.orelse.evmobility.modules.vehicles.dto.request.UpdateVehicleRequest;
import com.orelse.evmobility.modules.vehicles.dto.response.VehicleResponse;
import com.orelse.evmobility.modules.vehicles.entity.enums.VehicleStatus;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

public interface VehicleService {

    VehicleResponse createVehicle(CreateVehicleRequest request);

    VehicleResponse getVehicleById(UUID id);

    VehicleResponse getVehicleByPlate(String licensePlate);

    List<VehicleResponse> getVehiclesByFleetId(UUID fleetId);

    PageResponse<VehicleResponse> filterVehicles(UUID fleetId, VehicleStatus status, String query, Pageable pageable);

    VehicleResponse updateVehicle(UUID id, UpdateVehicleRequest request);
}
