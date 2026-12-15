package com.orelse.evmobility.modules.sites.service.impl;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.auth.entity.Organization;
import com.orelse.evmobility.modules.auth.repository.OrganizationRepository;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.sites.dto.request.CreateSiteRequest;
import com.orelse.evmobility.modules.sites.dto.request.UpdateSiteRequest;
import com.orelse.evmobility.modules.sites.dto.response.SiteResponse;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.modules.sites.service.SiteService;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class SiteServiceImpl implements SiteService {

    private final SiteRepository siteRepository;
    private final ChargerRepository chargerRepository;
    private final OrganizationRepository organizationRepository;
    private final AccessControlService accessControlService;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public SiteResponse createSite(CreateSiteRequest request) {
        log.info("Creating charging site with code: {}", request.getSiteCode());
        if (siteRepository.existsBySiteCode(request.getSiteCode())) {
            throw new ConflictException("Site with code already exists: " + request.getSiteCode());
        }

        UUID targetOrgId = accessControlService.resolveOrganizationScope(request.getOrganizationId());
        Organization organization = targetOrgId != null
                ? organizationRepository.findById(targetOrgId)
                        .orElseThrow(() -> new ResourceNotFoundException("Organization", "id", targetOrgId))
                : organizationRepository.findAllByOrderByNameAsc().stream().findFirst().orElse(null);

        Site site = Site.builder()
                .siteCode(request.getSiteCode().toUpperCase().trim())
                .name(request.getName().trim())
                .address(request.getAddress().trim())
                .city(request.getCity().trim())
                .state(request.getState().trim())
                .postalCode(request.getPostalCode().trim())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .totalGridCapacityKw(request.getTotalGridCapacityKw())
                .status(request.getStatus() != null ? request.getStatus() : SiteStatus.ACTIVE)
                .organization(organization)
                .build();

        Site savedSite = siteRepository.save(site);
        auditLogService.logCurrentActor(
                "SITE_CREATED",
                "SITE",
                savedSite.getId().toString(),
                "SUCCESS",
                "Created charging site " + savedSite.getSiteCode() + " (" + savedSite.getName() + ")"
        );
        return mapToResponse(savedSite);
    }

    @Override
    @Transactional(readOnly = true)
    public SiteResponse getSiteById(UUID id) {
        Site site = siteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Site", "id", id));
        accessControlService.assertSiteAccess(site);
        return mapToResponse(site);
    }

    @Override
    @Transactional(readOnly = true)
    public SiteResponse getSiteByCode(String siteCode) {
        Site site = siteRepository.findBySiteCode(siteCode)
                .orElseThrow(() -> new ResourceNotFoundException("Site", "siteCode", siteCode));
        accessControlService.assertSiteAccess(site);
        return mapToResponse(site);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SiteResponse> searchSites(String city, SiteStatus status, String query, Pageable pageable) {
        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        UUID orgId = accessControlService.resolveOrganizationScope(null);
        boolean useSiteFilter = accessControlService.isSiteScoped(principal);
        Set<UUID> allowedSiteIds = principal.getAssignedSiteIds();

        if (useSiteFilter && allowedSiteIds.isEmpty()) {
            return PageResponse.from(Page.empty(pageable));
        }

        String cleanCity = (city != null && !city.trim().isEmpty()) ? city.trim().toLowerCase() : null;
        String cleanQuery = (query != null && !query.trim().isEmpty())
                ? "%" + query.trim().toLowerCase() + "%"
                : null;

        Page<Site> page = siteRepository.searchScopedSites(
                orgId,
                useSiteFilter,
                useSiteFilter ? allowedSiteIds : List.of(UUID.randomUUID()),
                cleanCity,
                status,
                cleanQuery,
                pageable
        );
        return PageResponse.from(page.map(this::mapToResponse));
    }

    @Override
    @Transactional
    public SiteResponse updateSite(UUID id, UpdateSiteRequest request) {
        log.info("Updating charging site with id: {}", id);
        Site site = siteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Site", "id", id));
        accessControlService.assertSiteAccess(site);

        if (request.getName() != null) site.setName(request.getName().trim());
        if (request.getAddress() != null) site.setAddress(request.getAddress().trim());
        if (request.getCity() != null) site.setCity(request.getCity().trim());
        if (request.getState() != null) site.setState(request.getState().trim());
        if (request.getPostalCode() != null) site.setPostalCode(request.getPostalCode().trim());
        if (request.getLatitude() != null) site.setLatitude(request.getLatitude());
        if (request.getLongitude() != null) site.setLongitude(request.getLongitude());
        if (request.getTotalGridCapacityKw() != null) site.setTotalGridCapacityKw(request.getTotalGridCapacityKw());
        if (request.getStatus() != null) site.setStatus(request.getStatus());

        Site updatedSite = siteRepository.save(site);
        auditLogService.logCurrentActor(
                "SITE_UPDATED",
                "SITE",
                updatedSite.getId().toString(),
                "SUCCESS",
                "Updated charging site " + updatedSite.getSiteCode()
        );
        return mapToResponse(updatedSite);
    }

    @Override
    @Transactional
    public void deleteSite(UUID id) {
        log.info("Decommissioning charging site with id: {}", id);
        Site site = siteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Site", "id", id));
        accessControlService.assertSiteAccess(site);

        List<Charger> chargers = chargerRepository.findBySiteId(id);
        boolean hasActiveSessions = chargers.stream().anyMatch(c ->
                c.getConnectors() != null && c.getConnectors().stream().anyMatch(conn -> conn.getCurrentStatus() == ConnectorStatus.CHARGING)
        );

        if (hasActiveSessions) {
            throw new BadRequestException("Cannot decommission site while active charging sessions are in progress.");
        }

        site.setStatus(SiteStatus.DECOMMISSIONED);
        siteRepository.save(site);
        auditLogService.logCurrentActor(
                "SITE_DECOMMISSIONED",
                "SITE",
                site.getId().toString(),
                "SUCCESS",
                "Decommissioned charging site " + site.getSiteCode()
        );
    }

    private SiteResponse mapToResponse(Site site) {
        List<Charger> chargers = chargerRepository.findBySiteId(site.getId());
        long chargerCount = chargers.size();

        BigDecimal activeLoad = BigDecimal.ZERO;
        for (Charger c : chargers) {
            if (c.getConnectors() != null) {
                for (var conn : c.getConnectors()) {
                    if (conn.getCurrentStatus() == ConnectorStatus.CHARGING) {
                        activeLoad = activeLoad.add(conn.getMaxPowerKw() != null ? conn.getMaxPowerKw().multiply(BigDecimal.valueOf(0.75)) : BigDecimal.ZERO);
                    }
                }
            }
        }

        return SiteResponse.builder()
                .id(site.getId())
                .siteCode(site.getSiteCode())
                .name(site.getName())
                .address(site.getAddress())
                .city(site.getCity())
                .state(site.getState())
                .postalCode(site.getPostalCode())
                .latitude(site.getLatitude())
                .longitude(site.getLongitude())
                .totalGridCapacityKw(site.getTotalGridCapacityKw())
                .status(site.getStatus())
                .organizationId(site.getOrganization() != null ? site.getOrganization().getId() : null)
                .organizationName(site.getOrganization() != null ? site.getOrganization().getName() : null)
                .activeLoadKw(activeLoad)
                .chargerCount(chargerCount)
                .stationCount((long) (site.getStations() != null ? site.getStations().size() : 1))
                .createdAt(site.getCreatedAt())
                .updatedAt(site.getUpdatedAt())
                .build();
    }
}
