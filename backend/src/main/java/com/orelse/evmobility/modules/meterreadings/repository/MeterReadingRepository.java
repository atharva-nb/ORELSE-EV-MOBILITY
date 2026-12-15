package com.orelse.evmobility.modules.meterreadings.repository;

import com.orelse.evmobility.modules.meterreadings.entity.MeterReading;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MeterReadingRepository extends JpaRepository<MeterReading, Long> {

    List<MeterReading> findBySessionIdOrderByRecordedAtAsc(UUID sessionId);

    Page<MeterReading> findBySessionIdOrderByRecordedAtDesc(UUID sessionId, Pageable pageable);

    Optional<MeterReading> findTopBySessionIdOrderByRecordedAtDesc(UUID sessionId);

    @Query("SELECT MAX(m.activePowerKw) FROM MeterReading m WHERE m.session.id = :sessionId")
    BigDecimal findPeakPowerForSession(@Param("sessionId") UUID sessionId);

    @Query("SELECT COALESCE(SUM(m.activePowerKw), 0) FROM MeterReading m WHERE m.session.status = 'IN_PROGRESS' AND m.recordedAt = (SELECT MAX(sub.recordedAt) FROM MeterReading sub WHERE sub.session = m.session)")
    BigDecimal calculateCurrentTotalActivePowerDraw();

    @Query("SELECT COALESCE(SUM(m.activePowerKw), 0) FROM MeterReading m WHERE m.session.status = 'IN_PROGRESS' AND " +
           "m.recordedAt = (SELECT MAX(sub.recordedAt) FROM MeterReading sub WHERE sub.session = m.session) AND " +
           "(:organizationId IS NULL OR m.session.charger.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR m.session.charger.station.site.id IN :allowedSiteIds) AND " +
           "(:useFleetFilter = false OR (m.session.fleet IS NOT NULL AND m.session.fleet.id IN :allowedFleetIds))")
    BigDecimal calculateCurrentScopedActivePowerDraw(@Param("organizationId") UUID organizationId,
                                                     @Param("useSiteFilter") boolean useSiteFilter,
                                                     @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
                                                     @Param("useFleetFilter") boolean useFleetFilter,
                                                     @Param("allowedFleetIds") Collection<UUID> allowedFleetIds);

    @Query("SELECT m FROM MeterReading m WHERE " +
           "(:sessionId IS NULL OR m.session.id = :sessionId) AND " +
           "(:chargerId IS NULL OR m.charger.id = :chargerId) AND " +
           "(:connectorId IS NULL OR m.connector.id = :connectorId) " +
           "ORDER BY m.recordedAt DESC")
    Page<MeterReading> filterMeterReadings(@Param("sessionId") UUID sessionId,
                                           @Param("chargerId") UUID chargerId,
                                           @Param("connectorId") UUID connectorId,
                                           Pageable pageable);

    @Query("SELECT m FROM MeterReading m WHERE " +
           "(:organizationId IS NULL OR m.session.charger.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR m.session.charger.station.site.id IN :allowedSiteIds) AND " +
           "(:sessionId IS NULL OR m.session.id = :sessionId) AND " +
           "(:chargerId IS NULL OR m.charger.id = :chargerId) AND " +
           "(:connectorId IS NULL OR m.connector.id = :connectorId) " +
           "ORDER BY m.recordedAt DESC")
    Page<MeterReading> filterScopedMeterReadings(@Param("organizationId") UUID organizationId,
                                                 @Param("useSiteFilter") boolean useSiteFilter,
                                                 @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
                                                 @Param("sessionId") UUID sessionId,
                                                 @Param("chargerId") UUID chargerId,
                                                 @Param("connectorId") UUID connectorId,
                                                 Pageable pageable);

    boolean existsBySessionIdAndRecordedAt(UUID sessionId, java.time.Instant recordedAt);
}
