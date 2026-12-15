package com.orelse.evmobility.modules.sites.repository;

import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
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
public interface SiteRepository extends JpaRepository<Site, UUID> {

    Optional<Site> findBySiteCode(String siteCode);

    boolean existsBySiteCode(String siteCode);

    Page<Site> findByStatus(SiteStatus status, Pageable pageable);

    @Query("SELECT s FROM Site s WHERE " +
           "(:city IS NULL OR LOWER(s.city) = :city) AND " +
           "(:status IS NULL OR s.status = :status) AND " +
           "(:query IS NULL OR LOWER(s.name) LIKE :query OR LOWER(s.siteCode) LIKE :query)")
    Page<Site> searchSites(@Param("city") String city,
                           @Param("status") SiteStatus status,
                           @Param("query") String query,
                           Pageable pageable);

    @Query("SELECT s FROM Site s WHERE " +
           "(:organizationId IS NULL OR s.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR s.id IN :allowedSiteIds) AND " +
           "(:city IS NULL OR LOWER(s.city) = :city) AND " +
           "(:status IS NULL OR s.status = :status) AND " +
           "(:query IS NULL OR LOWER(s.name) LIKE :query OR LOWER(s.siteCode) LIKE :query)")
    Page<Site> searchScopedSites(@Param("organizationId") UUID organizationId,
                                 @Param("useSiteFilter") boolean useSiteFilter,
                                 @Param("allowedSiteIds") Collection<UUID> allowedSiteIds,
                                 @Param("city") String city,
                                 @Param("status") SiteStatus status,
                                 @Param("query") String query,
                                 Pageable pageable);

    @Query("SELECT s FROM Site s WHERE " +
           "(:organizationId IS NULL OR s.organization.id = :organizationId) AND " +
           "(:useSiteFilter = false OR s.id IN :allowedSiteIds)")
    List<Site> findScopedSites(@Param("organizationId") UUID organizationId,
                               @Param("useSiteFilter") boolean useSiteFilter,
                               @Param("allowedSiteIds") Collection<UUID> allowedSiteIds);

    @Query("SELECT s FROM Site s WHERE s.isPublic = true AND s.status = com.orelse.evmobility.modules.sites.entity.enums.SiteStatus.ACTIVE " +
           "AND s.latitude IS NOT NULL AND s.longitude IS NOT NULL " +
           "AND s.latitude BETWEEN :minLat AND :maxLat AND s.longitude BETWEEN :minLng AND :maxLng")
    List<Site> findPublicInBox(@Param("minLat") java.math.BigDecimal minLat, @Param("maxLat") java.math.BigDecimal maxLat,
                               @Param("minLng") java.math.BigDecimal minLng, @Param("maxLng") java.math.BigDecimal maxLng);

    @Query("SELECT s FROM Site s WHERE s.isPublic = true AND s.status = com.orelse.evmobility.modules.sites.entity.enums.SiteStatus.ACTIVE " +
           "AND (LOWER(s.name) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(s.city) LIKE LOWER(CONCAT('%', :q, '%')) " +
           "OR LOWER(s.address) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(s.postalCode) LIKE LOWER(CONCAT('%', :q, '%')))")
    List<Site> searchPublic(@Param("q") String q);
}
