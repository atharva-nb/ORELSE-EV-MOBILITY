package com.orelse.evmobility.modules.fleets.repository;

import com.orelse.evmobility.modules.fleets.entity.FleetVehicle;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FleetVehicleRepository extends JpaRepository<FleetVehicle, UUID> {

    List<FleetVehicle> findByFleetIdAndIsActiveTrue(UUID fleetId);

    Page<FleetVehicle> findByFleetId(UUID fleetId, Pageable pageable);

    Optional<FleetVehicle> findByVehicleIdAndIsActiveTrue(UUID vehicleId);

    boolean existsByFleetIdAndVehicleIdAndIsActiveTrue(UUID fleetId, UUID vehicleId);
}
