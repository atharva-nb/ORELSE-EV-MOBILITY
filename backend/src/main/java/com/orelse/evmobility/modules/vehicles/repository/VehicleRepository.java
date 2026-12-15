package com.orelse.evmobility.modules.vehicles.repository;

import com.orelse.evmobility.modules.vehicles.entity.Vehicle;
import com.orelse.evmobility.modules.vehicles.entity.enums.VehicleStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {

    Optional<Vehicle> findByLicensePlate(String licensePlate);

    Optional<Vehicle> findByVin(String vin);

    Optional<Vehicle> findByRfidTag(String rfidTag);

    boolean existsByLicensePlate(String licensePlate);

    boolean existsByVin(String vin);

    @Query("SELECT v FROM Vehicle v JOIN v.fleetVehicles fv WHERE fv.fleet.id = :fleetId AND fv.isActive = true")
    List<Vehicle> findByFleetId(@Param("fleetId") UUID fleetId);

    @Query("SELECT v FROM Vehicle v JOIN v.fleetVehicles fv WHERE fv.fleet.id = :fleetId AND fv.isActive = true")
    Page<Vehicle> findByFleetId(@Param("fleetId") UUID fleetId, Pageable pageable);

    @Query("SELECT DISTINCT v FROM Vehicle v LEFT JOIN v.fleetVehicles fv WHERE " +
           "(:fleetId IS NULL OR (fv.fleet.id = :fleetId AND fv.isActive = true)) AND " +
           "(:status IS NULL OR v.status = :status) AND " +
           "(:query IS NULL OR LOWER(v.licensePlate) LIKE :query OR LOWER(v.make) LIKE :query)")
    Page<Vehicle> filterVehicles(@Param("fleetId") UUID fleetId,
                                 @Param("status") VehicleStatus status,
                                 @Param("query") String query,
                                 Pageable pageable);

    @Query("SELECT DISTINCT v FROM Vehicle v LEFT JOIN v.fleetVehicles fv WHERE v.ownerUserId IS NULL AND " +
           "(:organizationId IS NULL OR v.fleetVehicles IS EMPTY OR (fv.isActive = true AND fv.fleet.organization.id = :organizationId)) AND " +
           "(:useFleetFilter = false OR (fv.isActive = true AND fv.fleet.id IN :allowedFleetIds)) AND " +
           "(:fleetId IS NULL OR (fv.fleet.id = :fleetId AND fv.isActive = true)) AND " +
           "(:status IS NULL OR v.status = :status) AND " +
           "(:query IS NULL OR LOWER(v.licensePlate) LIKE :query OR LOWER(v.make) LIKE :query)")
    Page<Vehicle> filterScopedVehicles(@Param("organizationId") UUID organizationId,
                                       @Param("useFleetFilter") boolean useFleetFilter,
                                       @Param("allowedFleetIds") Collection<UUID> allowedFleetIds,
                                       @Param("fleetId") UUID fleetId,
                                       @Param("status") VehicleStatus status,
                                       @Param("query") String query,
                                       Pageable pageable);

    @Query("SELECT COUNT(DISTINCT v) FROM Vehicle v LEFT JOIN v.fleetVehicles fv WHERE v.ownerUserId IS NULL AND " +
           "(:organizationId IS NULL OR v.fleetVehicles IS EMPTY OR (fv.isActive = true AND fv.fleet.organization.id = :organizationId)) AND " +
           "(:useFleetFilter = false OR (fv.isActive = true AND fv.fleet.id IN :allowedFleetIds))")
    long countScopedVehicles(@Param("organizationId") UUID organizationId,
                             @Param("useFleetFilter") boolean useFleetFilter,
                             @Param("allowedFleetIds") Collection<UUID> allowedFleetIds);

    List<Vehicle> findByOwnerUserIdOrderByCreatedAtDesc(UUID ownerUserId);
}
