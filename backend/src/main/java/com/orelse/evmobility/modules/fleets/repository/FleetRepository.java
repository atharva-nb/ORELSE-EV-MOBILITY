package com.orelse.evmobility.modules.fleets.repository;

import com.orelse.evmobility.modules.fleets.entity.Fleet;
import com.orelse.evmobility.modules.fleets.entity.enums.FleetStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FleetRepository extends JpaRepository<Fleet, UUID> {

    Optional<Fleet> findByFleetCode(String fleetCode);

    boolean existsByFleetCode(String fleetCode);

    Page<Fleet> findByStatus(FleetStatus status, Pageable pageable);

    @Query("SELECT f FROM Fleet f WHERE " +
           "(:status IS NULL OR f.status = :status) AND " +
           "(:query IS NULL OR LOWER(f.companyName) LIKE :query OR LOWER(f.fleetCode) LIKE :query)")
    Page<Fleet> searchFleets(@Param("status") FleetStatus status,
                             @Param("query") String query,
                             Pageable pageable);

    @Query("SELECT f FROM Fleet f WHERE " +
           "(:organizationId IS NULL OR f.organization.id = :organizationId) AND " +
           "(:useFleetFilter = false OR f.id IN :allowedFleetIds) AND " +
           "(:status IS NULL OR f.status = :status) AND " +
           "(:query IS NULL OR LOWER(f.companyName) LIKE :query OR LOWER(f.fleetCode) LIKE :query)")
    Page<Fleet> searchScopedFleets(@Param("organizationId") UUID organizationId,
                                   @Param("useFleetFilter") boolean useFleetFilter,
                                   @Param("allowedFleetIds") Collection<UUID> allowedFleetIds,
                                   @Param("status") FleetStatus status,
                                   @Param("query") String query,
                                   Pageable pageable);
}
