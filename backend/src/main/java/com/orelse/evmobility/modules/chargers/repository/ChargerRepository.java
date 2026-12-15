package com.orelse.evmobility.modules.chargers.repository;

import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.enums.ChargerStatus;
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
public interface ChargerRepository extends JpaRepository<Charger, UUID> {

    Optional<Charger> findByCmsChargerId(String cmsChargerId);

    boolean existsByCmsChargerId(String cmsChargerId);

    List<Charger> findByStationId(UUID stationId);

    @Query("SELECT c FROM Charger c WHERE c.station.site.id = :siteId")
    List<Charger> findBySiteId(@Param("siteId") UUID siteId);

    @Query("SELECT c FROM Charger c WHERE " +
           "(:siteId IS NULL OR c.station.site.id = :siteId) AND " +
           "(:status IS NULL OR c.connectivityStatus = :status)")
    Page<Charger> filterChargers(@Param("siteId") UUID siteId,
                                 @Param("status") ChargerStatus status,
                                 Pageable pageable);

    @Query("SELECT c FROM Charger c WHERE " +
           "(:organizationId IS NULL OR c.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR c.station.site.id IN :allowedSiteIds) AND " +
           "(:siteId IS NULL OR c.station.site.id = :siteId) AND " +
           "(:status IS NULL OR c.connectivityStatus = :status)")
    Page<Charger> filterScopedChargers(@Param("organizationId") UUID organizationId,
                                       @Param("useSiteFilter") boolean useSiteFilter,
                                       @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
                                       @Param("siteId") UUID siteId,
                                       @Param("status") ChargerStatus status,
                                       Pageable pageable);

    @Query("SELECT COUNT(c) FROM Charger c WHERE " +
           "(:organizationId IS NULL OR c.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR c.station.site.id IN :allowedSiteIds)")
    long countScopedChargers(@Param("organizationId") UUID organizationId,
                             @Param("useSiteFilter") boolean useSiteFilter,
                             @Param("allowedSiteIds") Collection<UUID> allowedSiteIds);

    @Query("SELECT COUNT(c) FROM Charger c WHERE " +
           "c.connectivityStatus = :status AND " +
           "(:organizationId IS NULL OR c.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR c.station.site.id IN :allowedSiteIds)")
    long countScopedByConnectivityStatus(@Param("status") ChargerStatus status,
                                         @Param("organizationId") UUID organizationId,
                                         @Param("useSiteFilter") boolean useSiteFilter,
                                         @Param("allowedSiteIds") Collection<UUID> allowedSiteIds);

    long countByConnectivityStatus(ChargerStatus status);

    List<Charger> findByConnectivityStatus(ChargerStatus status);
}
