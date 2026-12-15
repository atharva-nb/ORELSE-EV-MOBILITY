package com.orelse.evmobility.modules.finance.repository;

import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.finance.entity.enums.BillingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FinanceSyncRepository extends JpaRepository<FinanceSync, UUID> {

    Optional<FinanceSync> findBySessionId(UUID sessionId);

    Optional<FinanceSync> findByFinanceInvoiceRef(String financeInvoiceRef);

    Optional<FinanceSync> findByFinanceTransactionRef(String financeTransactionRef);

    Optional<FinanceSync> findByIdempotencyKey(String idempotencyKey);

    Page<FinanceSync> findBySyncStatus(BillingStatus status, Pageable pageable);

    @Query("SELECT f FROM FinanceSync f WHERE " +
           "(:organizationId IS NULL OR f.session.charger.station.site.organization.id = :organizationId) AND " +
           "(:status IS NULL OR f.syncStatus = :status)")
    Page<FinanceSync> findScopedBillingRecords(@Param("organizationId") UUID organizationId,
                                               @Param("status") BillingStatus status,
                                               Pageable pageable);

    @Query("SELECT COALESCE(SUM(f.totalAmountBilled), 0) FROM FinanceSync f WHERE f.syncStatus = 'SYNCED'")
    BigDecimal calculateTotalRevenueSynced();

    @Query("SELECT COALESCE(SUM(f.totalAmountBilled), 0) FROM FinanceSync f WHERE " +
           "(f.syncStatus = 'SYNCED' OR f.syncStatus = 'PAID') AND " +
           "(:organizationId IS NULL OR f.session.charger.station.site.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR f.session.charger.station.site.id IN :allowedSiteIds) AND " +
           "(:useFleetFilter = false OR (f.session.fleet IS NOT NULL AND f.session.fleet.id IN :allowedFleetIds))")
    BigDecimal calculateScopedTotalRevenueSynced(@Param("organizationId") UUID organizationId,
                                                 @Param("useSiteFilter") boolean useSiteFilter,
                                                 @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
                                                 @Param("useFleetFilter") boolean useFleetFilter,
                                                 @Param("allowedFleetIds") Collection<UUID> allowedFleetIds);
}
