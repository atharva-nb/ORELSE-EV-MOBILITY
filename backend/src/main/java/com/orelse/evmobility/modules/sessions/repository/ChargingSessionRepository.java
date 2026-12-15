package com.orelse.evmobility.modules.sessions.repository;

import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ChargingSessionRepository extends JpaRepository<ChargingSession, UUID> {

    Optional<ChargingSession> findBySessionCode(String sessionCode);

    Optional<ChargingSession> findByCmsSessionReference(String cmsSessionReference);

    List<ChargingSession> findByStatusIn(List<SessionStatus> statuses);

    List<ChargingSession> findTop10ByOrderByCreatedAtDesc();

    Page<ChargingSession> findByUserId(UUID userId, Pageable pageable);

    Page<ChargingSession> findByFleetId(UUID fleetId, Pageable pageable);

    @Query("SELECT s FROM ChargingSession s WHERE " +
           "(:userId IS NULL OR s.user.id = :userId) AND " +
           "(:fleetId IS NULL OR s.fleet.id = :fleetId) AND " +
           "(:siteId IS NULL OR s.charger.station.site.id = :siteId) AND " +
           "(:chargerId IS NULL OR s.charger.id = :chargerId) AND " +
           "(:connectorId IS NULL OR s.connector.id = :connectorId) AND " +
           "(:status IS NULL OR s.status = :status) AND " +
           "(cast(:startDate as timestamp) IS NULL OR s.createdAt >= :startDate) AND " +
           "(cast(:endDate as timestamp) IS NULL OR s.createdAt <= :endDate)")
    Page<ChargingSession> filterSessions(@Param("userId") UUID userId,
                                         @Param("fleetId") UUID fleetId,
                                         @Param("siteId") UUID siteId,
                                         @Param("chargerId") UUID chargerId,
                                         @Param("connectorId") UUID connectorId,
                                         @Param("status") SessionStatus status,
                                         @Param("startDate") Instant startDate,
                                         @Param("endDate") Instant endDate,
                                         Pageable pageable);

    @Query("SELECT s FROM ChargingSession s WHERE " +
           "(:organizationId IS NULL OR s.charger.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR s.charger.station.site.id IN :allowedSiteIds) AND " +
           "(:useFleetFilter = false OR (s.fleet IS NOT NULL AND s.fleet.id IN :allowedFleetIds)) AND " +
           "(:driverUserId IS NULL OR s.user.id = :driverUserId) AND " +
           "(:userId IS NULL OR s.user.id = :userId) AND " +
           "(:fleetId IS NULL OR s.fleet.id = :fleetId) AND " +
           "(:siteId IS NULL OR s.charger.station.site.id = :siteId) AND " +
           "(:chargerId IS NULL OR s.charger.id = :chargerId) AND " +
           "(:connectorId IS NULL OR s.connector.id = :connectorId) AND " +
           "(:status IS NULL OR s.status = :status) AND " +
           "(cast(:startDate as timestamp) IS NULL OR s.createdAt >= :startDate) AND " +
           "(cast(:endDate as timestamp) IS NULL OR s.createdAt <= :endDate)")
    Page<ChargingSession> filterScopedSessions(@Param("organizationId") UUID organizationId,
                                               @Param("useSiteFilter") boolean useSiteFilter,
                                               @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
                                               @Param("useFleetFilter") boolean useFleetFilter,
                                               @Param("allowedFleetIds") Collection<UUID> allowedFleetIds,
                                               @Param("driverUserId") UUID driverUserId,
                                               @Param("userId") UUID userId,
                                               @Param("fleetId") UUID fleetId,
                                               @Param("siteId") UUID siteId,
                                               @Param("chargerId") UUID chargerId,
                                               @Param("connectorId") UUID connectorId,
                                               @Param("status") SessionStatus status,
                                               @Param("startDate") Instant startDate,
                                               @Param("endDate") Instant endDate,
                                               Pageable pageable);

    @Query("SELECT s FROM ChargingSession s WHERE " +
           "(:fleetId IS NULL OR s.fleet.id = :fleetId) AND " +
           "(:siteId IS NULL OR s.charger.station.site.id = :siteId) AND " +
           "s.status = 'COMPLETED' " +
           "ORDER BY s.createdAt DESC")
    List<ChargingSession> findCompletedSessionsForReport(@Param("fleetId") UUID fleetId,
                                                         @Param("siteId") UUID siteId);

    @Query("SELECT s FROM ChargingSession s WHERE " +
           "(:organizationId IS NULL OR s.charger.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR s.charger.station.site.id IN :allowedSiteIds) AND " +
           "(:useFleetFilter = false OR (s.fleet IS NOT NULL AND s.fleet.id IN :allowedFleetIds)) AND " +
           "(:fleetId IS NULL OR s.fleet.id = :fleetId) AND " +
           "(:siteId IS NULL OR s.charger.station.site.id = :siteId) AND " +
           "s.status = 'COMPLETED' " +
           "ORDER BY s.createdAt DESC")
    List<ChargingSession> findScopedCompletedSessionsForReport(@Param("organizationId") UUID organizationId,
                                                               @Param("useSiteFilter") boolean useSiteFilter,
                                                               @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
                                                               @Param("useFleetFilter") boolean useFleetFilter,
                                                               @Param("allowedFleetIds") Collection<UUID> allowedFleetIds,
                                                               @Param("fleetId") UUID fleetId,
                                                               @Param("siteId") UUID siteId);

    List<ChargingSession> findByStatusOrderByCreatedAtDesc(SessionStatus status);

    @Query("SELECT COUNT(s) FROM ChargingSession s WHERE s.status = 'IN_PROGRESS'")
    long countActiveSessions();

    @Query("SELECT COUNT(s) FROM ChargingSession s WHERE s.status = 'IN_PROGRESS' AND " +
           "(:organizationId IS NULL OR s.charger.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR s.charger.station.site.id IN :allowedSiteIds) AND " +
           "(:useFleetFilter = false OR (s.fleet IS NOT NULL AND s.fleet.id IN :allowedFleetIds))")
    long countScopedActiveSessions(@Param("organizationId") UUID organizationId,
                                   @Param("useSiteFilter") boolean useSiteFilter,
                                   @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
                                   @Param("useFleetFilter") boolean useFleetFilter,
                                   @Param("allowedFleetIds") Collection<UUID> allowedFleetIds);

    long countByStatus(SessionStatus status);

    @Query("SELECT COALESCE(SUM(s.totalEnergyKwh), 0) FROM ChargingSession s WHERE s.status = 'COMPLETED'")
    BigDecimal calculateTotalEnergyDispensed();

    @Query("SELECT COALESCE(SUM(s.totalEnergyKwh), 0) FROM ChargingSession s WHERE s.status = 'COMPLETED' AND " +
           "(:organizationId IS NULL OR s.charger.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR s.charger.station.site.id IN :allowedSiteIds) AND " +
           "(:useFleetFilter = false OR (s.fleet IS NOT NULL AND s.fleet.id IN :allowedFleetIds))")
    BigDecimal calculateScopedTotalEnergyDispensed(@Param("organizationId") UUID organizationId,
                                                   @Param("useSiteFilter") boolean useSiteFilter,
                                                   @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
                                                   @Param("useFleetFilter") boolean useFleetFilter,
                                                   @Param("allowedFleetIds") Collection<UUID> allowedFleetIds);

    @Query("SELECT COALESCE(SUM(s.totalEnergyKwh), 0) FROM ChargingSession s WHERE s.status = 'COMPLETED' AND s.createdAt >= :since")
    BigDecimal calculateTotalEnergyDispensedSince(@Param("since") Instant since);

    @Query("SELECT COALESCE(SUM(s.totalEnergyKwh), 0) FROM ChargingSession s WHERE s.status = 'COMPLETED' AND s.createdAt >= :since AND " +
           "(:organizationId IS NULL OR s.charger.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR s.charger.station.site.id IN :allowedSiteIds) AND " +
           "(:useFleetFilter = false OR (s.fleet IS NOT NULL AND s.fleet.id IN :allowedFleetIds))")
    BigDecimal calculateScopedTotalEnergyDispensedSince(@Param("since") Instant since,
                                                        @Param("organizationId") UUID organizationId,
                                                        @Param("useSiteFilter") boolean useSiteFilter,
                                                        @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
                                                        @Param("useFleetFilter") boolean useFleetFilter,
                                                        @Param("allowedFleetIds") Collection<UUID> allowedFleetIds);

    @Query("SELECT COALESCE(SUM(s.totalEnergyKwh), 0) FROM ChargingSession s WHERE " +
           "(:siteId IS NULL OR s.charger.station.site.id = :siteId) AND " +
           "(cast(:startDate as timestamp) IS NULL OR s.createdAt >= :startDate) AND " +
           "(cast(:endDate as timestamp) IS NULL OR s.createdAt <= :endDate)")
    BigDecimal calculateEnergyBySiteAndDateRange(@Param("siteId") UUID siteId,
                                                 @Param("startDate") Instant startDate,
                                                 @Param("endDate") Instant endDate);

    @Query("SELECT COALESCE(SUM(s.totalEnergyKwh), 0) FROM ChargingSession s WHERE " +
           "(:organizationId IS NULL OR s.charger.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR s.charger.station.site.id IN :allowedSiteIds) AND " +
           "(:useFleetFilter = false OR (s.fleet IS NOT NULL AND s.fleet.id IN :allowedFleetIds)) AND " +
           "(:siteId IS NULL OR s.charger.station.site.id = :siteId) AND " +
           "(cast(:startDate as timestamp) IS NULL OR s.createdAt >= :startDate) AND " +
           "(cast(:endDate as timestamp) IS NULL OR s.createdAt <= :endDate)")
    BigDecimal calculateScopedEnergyBySiteAndDateRange(@Param("organizationId") UUID organizationId,
                                                       @Param("useSiteFilter") boolean useSiteFilter,
                                                       @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
                                                       @Param("useFleetFilter") boolean useFleetFilter,
                                                       @Param("allowedFleetIds") Collection<UUID> allowedFleetIds,
                                                       @Param("siteId") UUID siteId,
                                                       @Param("startDate") Instant startDate,
                                                       @Param("endDate") Instant endDate);

    @Query("SELECT COALESCE(SUM(s.totalEnergyKwh), 0) FROM ChargingSession s WHERE s.fleet.id = :fleetId AND s.status = 'COMPLETED'")
    BigDecimal calculateTotalEnergyByFleetId(@Param("fleetId") UUID fleetId);

    @Query("SELECT COUNT(s) FROM ChargingSession s WHERE s.fleet.id = :fleetId AND s.status = 'IN_PROGRESS'")
    long countActiveSessionsByFleetId(@Param("fleetId") UUID fleetId);

    @Query("SELECT s FROM ChargingSession s WHERE s.connector.id = :connectorId AND s.status IN :statuses ORDER BY s.createdAt DESC")
    List<ChargingSession> findByConnectorAndStatuses(@Param("connectorId") UUID connectorId, @Param("statuses") Collection<SessionStatus> statuses);

    @Query("SELECT COUNT(s) > 0 FROM ChargingSession s WHERE s.user.id = :userId AND s.status IN :statuses")
    boolean existsByUserAndStatuses(@Param("userId") UUID userId, @Param("statuses") Collection<SessionStatus> statuses);

    @Query("SELECT s FROM ChargingSession s WHERE s.status = :status AND s.startRequestedAt < :before")
    List<ChargingSession> findRequestedBefore(@Param("status") SessionStatus status, @Param("before") Instant before);

    @Query("SELECT s FROM ChargingSession s WHERE s.status = :status AND s.stopRequestedAt < :before")
    List<ChargingSession> findStopRequestedBefore(@Param("status") SessionStatus status, @Param("before") Instant before);

    @Query("SELECT s FROM ChargingSession s WHERE s.user.id = :userId ORDER BY s.createdAt DESC")
    Page<ChargingSession> findDriverSessions(@Param("userId") UUID userId, Pageable pageable);

    @Query("SELECT s FROM ChargingSession s WHERE s.status IN :statuses")
    List<ChargingSession> findOpen(@Param("statuses") Collection<SessionStatus> statuses);

    @Query("SELECT s FROM ChargingSession s WHERE s.stopTime >= :from AND s.stopTime < :to AND s.status = 'COMPLETED'")
    List<ChargingSession> findCompletedBetween(@Param("from") Instant from, @Param("to") Instant to);
}
