package com.orelse.evmobility.modules.fleets.repository;

import com.orelse.evmobility.modules.fleets.entity.FleetDriver;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FleetDriverRepository extends JpaRepository<FleetDriver, UUID> {

    List<FleetDriver> findByFleetId(UUID fleetId);

    Page<FleetDriver> findByFleetId(UUID fleetId, Pageable pageable);

    Optional<FleetDriver> findByUserId(UUID userId);

    Optional<FleetDriver> findByRfidTag(String rfidTag);

    boolean existsByFleetIdAndUserId(UUID fleetId, UUID userId);
}
