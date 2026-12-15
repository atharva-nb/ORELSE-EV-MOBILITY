package com.orelse.evmobility.modules.chargers.repository;

import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ConnectorRepository extends JpaRepository<Connector, UUID> {

    List<Connector> findByChargerId(UUID chargerId);

    Optional<Connector> findByChargerIdAndConnectorIndex(UUID chargerId, Integer connectorIndex);

    @Query("SELECT c FROM Connector c WHERE c.charger.cmsChargerId = :cmsChargerId AND c.connectorIndex = :connectorIndex")
    Optional<Connector> findByCmsChargerIdAndIndex(@Param("cmsChargerId") String cmsChargerId,
                                                  @Param("connectorIndex") Integer connectorIndex);

    long countByCurrentStatus(ConnectorStatus status);

    @Query("SELECT COUNT(c) FROM Connector c WHERE " +
           "(:organizationId IS NULL OR c.charger.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR c.charger.station.site.id IN :allowedSiteIds)")
    long countScopedConnectors(@Param("organizationId") UUID organizationId,
                               @Param("useSiteFilter") boolean useSiteFilter,
                               @Param("allowedSiteIds") Collection<UUID> allowedSiteIds);

    @Query("SELECT COUNT(c) FROM Connector c WHERE c.currentStatus = :status AND " +
           "(:organizationId IS NULL OR c.charger.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR c.charger.station.site.id IN :allowedSiteIds)")
    long countScopedByCurrentStatus(@Param("status") ConnectorStatus status,
                                    @Param("organizationId") UUID organizationId,
                                    @Param("useSiteFilter") boolean useSiteFilter,
                                    @Param("allowedSiteIds") Collection<UUID> allowedSiteIds);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Connector c WHERE c.id = :id")
    Optional<Connector> findByIdForUpdate(@Param("id") UUID id);
}
