package com.orelse.evmobility.modules.vehicles.mapper;

import com.orelse.evmobility.modules.fleets.entity.FleetVehicle;
import com.orelse.evmobility.modules.vehicles.dto.response.VehicleResponse;
import com.orelse.evmobility.modules.vehicles.entity.Vehicle;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class VehicleMapper {

    public VehicleResponse toResponse(Vehicle vehicle) {
        if (vehicle == null) {
            return null;
        }

        UUID fleetId = null;
        String fleetCode = null;
        String fleetName = null;

        if (vehicle.getFleetVehicles() != null) {
            for (FleetVehicle fv : vehicle.getFleetVehicles()) {
                if (Boolean.TRUE.equals(fv.getIsActive()) && fv.getFleet() != null) {
                    fleetId = fv.getFleet().getId();
                    fleetCode = fv.getFleet().getFleetCode();
                    fleetName = fv.getFleet().getCompanyName();
                    break;
                }
            }
        }

        return VehicleResponse.builder()
                .id(vehicle.getId())
                .fleetId(fleetId)
                .fleetCode(fleetCode)
                .fleetName(fleetName)
                .licensePlate(vehicle.getLicensePlate())
                .vin(vehicle.getVin())
                .make(vehicle.getMake())
                .model(vehicle.getModel())
                .batteryCapacityKwh(vehicle.getBatteryCapacityKwh())
                .supportedConnectors(vehicle.getSupportedConnectors())
                .rfidTag(vehicle.getRfidTag())
                .status(vehicle.getStatus())
                .createdAt(vehicle.getCreatedAt())
                .build();
    }
}
