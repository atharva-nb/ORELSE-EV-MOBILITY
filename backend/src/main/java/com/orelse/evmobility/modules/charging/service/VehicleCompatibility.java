package com.orelse.evmobility.modules.charging.service;

import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorType;
import com.orelse.evmobility.modules.vehicles.entity.Vehicle;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Connector compatibility from the vehicle's declared connector list (comma-separated, e.g. "CCS2,TYPE_2"). */
public final class VehicleCompatibility {

    private VehicleCompatibility() { }

    public static Set<String> connectors(Vehicle vehicle) {
        if (vehicle == null || vehicle.getSupportedConnectors() == null) return Set.of();
        return Arrays.stream(vehicle.getSupportedConnectors().split("[,;\\s]+"))
                .map(s -> s.trim().toUpperCase(Locale.ROOT).replace("-", "_").replace("TYPE2", "TYPE_2"))
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
    }

    public static boolean supports(Vehicle vehicle, ConnectorType type) {
        return type != null && connectors(vehicle).contains(type.name());
    }
}
