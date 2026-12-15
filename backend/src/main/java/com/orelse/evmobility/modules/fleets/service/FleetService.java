package com.orelse.evmobility.modules.fleets.service;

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
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface FleetService {

    FleetResponse createFleet(CreateFleetRequest request);

    FleetResponse getFleetById(UUID id);

    FleetResponse getFleetByCode(String fleetCode);

    PageResponse<FleetResponse> searchFleets(FleetStatus status, String query, Pageable pageable);

    FleetResponse updateFleet(UUID id, UpdateFleetRequest request);

    FleetDriverResponse addDriverToFleet(UUID fleetId, AddFleetDriverRequest request);

    List<FleetDriverResponse> getFleetDrivers(UUID fleetId);

    void updateFleetBalance(UUID fleetId, BigDecimal delta);

    FleetVehicleResponse assignVehicleToFleet(UUID fleetId, AssignFleetVehicleRequest request);

    void unassignVehicleFromFleet(UUID fleetId, UUID vehicleId);

    List<FleetVehicleResponse> getFleetAssignedVehicles(UUID fleetId);

    FleetUtilizationResponse getFleetUtilization(UUID fleetId);
}
