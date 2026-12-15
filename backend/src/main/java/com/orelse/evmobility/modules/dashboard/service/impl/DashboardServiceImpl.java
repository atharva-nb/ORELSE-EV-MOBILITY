package com.orelse.evmobility.modules.dashboard.service.impl;

import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.enums.ChargerStatus;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.dashboard.dto.response.*;
import com.orelse.evmobility.modules.dashboard.service.DashboardService;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import com.orelse.evmobility.modules.fleets.repository.FleetRepository;
import com.orelse.evmobility.modules.meterreadings.repository.MeterReadingRepository;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.modules.vehicles.repository.VehicleRepository;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class DashboardServiceImpl implements DashboardService {

    private static final Collection<UUID> DUMMY_IDS = List.of(UUID.randomUUID());

    private final SiteRepository siteRepository;
    private final ChargerRepository chargerRepository;
    private final ConnectorRepository connectorRepository;
    private final ChargingSessionRepository sessionRepository;
    private final MeterReadingRepository meterReadingRepository;
    private final FinanceSyncRepository financeSyncRepository;
    private final FleetRepository fleetRepository;
    private final VehicleRepository vehicleRepository;
    private final AccessControlService accessControlService;

    @Override
    @Transactional(readOnly = true)
    public ExecutiveKpiResponse getExecutiveKpis() {
        ScopeContext ctx = resolveScope();

        long totalSites = ctx.scopedSites.size();
        long totalChargers = ctx.emptySiteScope() ? 0 : chargerRepository.countScopedChargers(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam());
        long onlineChargers = ctx.emptySiteScope() ? 0 : chargerRepository.countScopedByConnectivityStatus(
                ChargerStatus.ONLINE, ctx.orgId, ctx.useSiteFilter, ctx.siteParam());
        double uptime = totalChargers > 0
                ? Math.round(((double) onlineChargers / totalChargers) * 10000.0) / 100.0
                : 100.0;

        long totalConnectors = ctx.emptySiteScope() ? 0 : connectorRepository.countScopedConnectors(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam());
        long availableConnectors = ctx.emptySiteScope() ? 0 : connectorRepository.countScopedByCurrentStatus(
                ConnectorStatus.AVAILABLE, ctx.orgId, ctx.useSiteFilter, ctx.siteParam());
        long chargingConnectors = ctx.emptySiteScope() ? 0 : connectorRepository.countScopedByCurrentStatus(
                ConnectorStatus.CHARGING, ctx.orgId, ctx.useSiteFilter, ctx.siteParam());
        long faultedConnectors = ctx.emptySiteScope() ? 0 : connectorRepository.countScopedByCurrentStatus(
                ConnectorStatus.FAULTED, ctx.orgId, ctx.useSiteFilter, ctx.siteParam());

        long activeSessions = ctx.emptySessionScope() ? 0 : sessionRepository.countScopedActiveSessions(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam(), ctx.useFleetFilter, ctx.fleetParam());
        BigDecimal currentPowerDraw = ctx.emptySessionScope() ? BigDecimal.ZERO : meterReadingRepository.calculateCurrentScopedActivePowerDraw(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam(), ctx.useFleetFilter, ctx.fleetParam());

        Instant startOfDay = Instant.now().truncatedTo(ChronoUnit.DAYS);
        BigDecimal energyToday = ctx.emptySessionScope() ? BigDecimal.ZERO : sessionRepository.calculateScopedTotalEnergyDispensedSince(
                startOfDay, ctx.orgId, ctx.useSiteFilter, ctx.siteParam(), ctx.useFleetFilter, ctx.fleetParam());
        BigDecimal revenue = ctx.emptySessionScope() ? BigDecimal.ZERO : financeSyncRepository.calculateScopedTotalRevenueSynced(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam(), ctx.useFleetFilter, ctx.fleetParam());

        long totalFleets = ctx.emptyFleetScope() ? 0 : fleetRepository.searchScopedFleets(
                ctx.orgId, ctx.useFleetFilter, ctx.fleetParam(), null, null, PageRequest.of(0, 1)).getTotalElements();
        long totalVehicles = ctx.emptyFleetScope() ? 0 : vehicleRepository.countScopedVehicles(
                ctx.orgId, ctx.useFleetFilter, ctx.fleetParam());

        return ExecutiveKpiResponse.builder()
                .totalSites(totalSites)
                .totalChargers(totalChargers)
                .onlineChargers(onlineChargers)
                .chargerUptimePercentage(uptime)
                .totalConnectors(totalConnectors)
                .availableConnectors(availableConnectors)
                .chargingConnectors(chargingConnectors)
                .faultedConnectors(faultedConnectors)
                .activeChargingSessions(activeSessions)
                .currentTotalPowerDrawKw(currentPowerDraw)
                .totalEnergyDispensedTodayKwh(energyToday)
                .totalRevenueCollected(revenue)
                .totalFleets(totalFleets)
                .totalVehicles(totalVehicles)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StationOccupancyResponse> getStationOccupancyBreakdown() {
        ScopeContext ctx = resolveScope();
        List<StationOccupancyResponse> list = new ArrayList<>();

        for (Site site : ctx.scopedSites) {
            List<Charger> chargers = chargerRepository.findBySiteId(site.getId());
            int total = 0;
            int occupied = 0;

            for (Charger c : chargers) {
                if (c.getConnectors() != null) {
                    for (var conn : c.getConnectors()) {
                        total++;
                        if (conn.getCurrentStatus() == ConnectorStatus.CHARGING) {
                            occupied++;
                        }
                    }
                }
            }

            double rate = total > 0 ? Math.round(((double) occupied / total) * 10000.0) / 100.0 : 0.0;

            list.add(StationOccupancyResponse.builder()
                    .stationId(site.getId())
                    .stationCode(site.getSiteCode())
                    .stationName(site.getName())
                    .totalConnectors(total)
                    .occupiedConnectors(occupied)
                    .availableConnectors(Math.max(0, total - occupied))
                    .occupancyPercentage(rate)
                    .build());
        }

        return list;
    }

    @Override
    @Transactional(readOnly = true)
    public DashboardSummaryResponse getDashboardSummary() {
        ScopeContext ctx = resolveScope();

        long totalSites = ctx.scopedSites.size();
        long totalChargers = ctx.emptySiteScope() ? 0 : chargerRepository.countScopedChargers(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam());
        long onlineChargers = ctx.emptySiteScope() ? 0 : chargerRepository.countScopedByConnectivityStatus(
                ChargerStatus.ONLINE, ctx.orgId, ctx.useSiteFilter, ctx.siteParam());
        long offlineChargers = Math.max(0, totalChargers - onlineChargers);
        double uptime = totalChargers > 0
                ? Math.round(((double) onlineChargers / totalChargers) * 10000.0) / 100.0
                : 100.0;

        long activeSessions = ctx.emptySessionScope() ? 0 : sessionRepository.countScopedActiveSessions(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam(), ctx.useFleetFilter, ctx.fleetParam());
        BigDecimal totalEnergy = ctx.emptySessionScope() ? BigDecimal.ZERO : sessionRepository.calculateScopedTotalEnergyDispensed(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam(), ctx.useFleetFilter, ctx.fleetParam());
        BigDecimal currentPower = ctx.emptySessionScope() ? BigDecimal.ZERO : meterReadingRepository.calculateCurrentScopedActivePowerDraw(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam(), ctx.useFleetFilter, ctx.fleetParam());
        BigDecimal todayRevenue = ctx.emptySessionScope() ? BigDecimal.ZERO : financeSyncRepository.calculateScopedTotalRevenueSynced(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam(), ctx.useFleetFilter, ctx.fleetParam());

        List<RecentChargingActivityResponse> recentActivity = getRecentChargingActivity();

        return DashboardSummaryResponse.builder()
                .totalSites(totalSites)
                .totalChargers(totalChargers)
                .onlineChargers(onlineChargers)
                .offlineChargers(offlineChargers)
                .chargerUptimePercentage(uptime)
                .activeChargingSessions(activeSessions)
                .totalEnergyConsumptionKwh(totalEnergy)
                .currentTotalPowerDrawKw(currentPower)
                .todayRevenue(todayRevenue)
                .recentChargingActivity(recentActivity)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public long getTotalSites() {
        return resolveScope().scopedSites.size();
    }

    @Override
    @Transactional(readOnly = true)
    public long getTotalChargers() {
        ScopeContext ctx = resolveScope();
        return ctx.emptySiteScope() ? 0 : chargerRepository.countScopedChargers(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam());
    }

    @Override
    @Transactional(readOnly = true)
    public ChargerStatusSummaryResponse getChargerStatusSummary() {
        ScopeContext ctx = resolveScope();
        long total = ctx.emptySiteScope() ? 0 : chargerRepository.countScopedChargers(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam());
        long online = ctx.emptySiteScope() ? 0 : chargerRepository.countScopedByConnectivityStatus(
                ChargerStatus.ONLINE, ctx.orgId, ctx.useSiteFilter, ctx.siteParam());
        long offline = Math.max(0, total - online);
        double uptime = total > 0
                ? Math.round(((double) online / total) * 10000.0) / 100.0
                : 100.0;

        return ChargerStatusSummaryResponse.builder()
                .totalChargers(total)
                .onlineChargers(online)
                .offlineChargers(offline)
                .uptimePercentage(uptime)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public long getActiveChargingSessionsCount() {
        ScopeContext ctx = resolveScope();
        return ctx.emptySessionScope() ? 0 : sessionRepository.countScopedActiveSessions(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam(), ctx.useFleetFilter, ctx.fleetParam());
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal getTotalEnergyConsumptionKwh() {
        ScopeContext ctx = resolveScope();
        return ctx.emptySessionScope() ? BigDecimal.ZERO : sessionRepository.calculateScopedTotalEnergyDispensed(
                ctx.orgId, ctx.useSiteFilter, ctx.siteParam(), ctx.useFleetFilter, ctx.fleetParam());
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecentChargingActivityResponse> getRecentChargingActivity() {
        ScopeContext ctx = resolveScope();
        if (ctx.emptySessionScope()) {
            return Collections.emptyList();
        }

        List<ChargingSession> sessions = sessionRepository.filterScopedSessions(
                ctx.orgId,
                ctx.useSiteFilter,
                ctx.siteParam(),
                ctx.useFleetFilter,
                ctx.fleetParam(),
                null, null, null, null, null, null, null, null, null,
                PageRequest.of(0, 10, Sort.by("createdAt").descending())
        ).getContent();

        List<RecentChargingActivityResponse> list = new ArrayList<>();
        for (ChargingSession s : sessions) {
            String siteName = "N/A";
            String chargerCmsId = "N/A";
            if (s.getCharger() != null) {
                chargerCmsId = s.getCharger().getCmsChargerId();
                if (s.getCharger().getStation() != null && s.getCharger().getStation().getSite() != null) {
                    siteName = s.getCharger().getStation().getSite().getName();
                }
            }

            list.add(RecentChargingActivityResponse.builder()
                    .sessionId(s.getId())
                    .sessionCode(s.getSessionCode())
                    .cmsSessionReference(s.getCmsSessionReference())
                    .siteName(siteName)
                    .chargerCmsId(chargerCmsId)
                    .connectorType(s.getConnector() != null ? s.getConnector().getType().name() : "N/A")
                    .userFullName(s.getUser() != null ? s.getUser().getFullName() : "N/A")
                    .vehicleLicensePlate(s.getVehicle() != null ? s.getVehicle().getLicensePlate() : "N/A")
                    .fleetName(s.getFleet() != null ? s.getFleet().getCompanyName() : "N/A")
                    .status(s.getStatus().name())
                    .totalEnergyKwh(s.getTotalEnergyKwh())
                    .peakPowerKw(s.getPeakPowerKw())
                    .startTime(s.getStartTime())
                    .stopTime(s.getStopTime())
                    .createdAt(s.getCreatedAt())
                    .build());
        }

        return list;
    }

    private ScopeContext resolveScope() {
        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        UUID orgId = accessControlService.resolveOrganizationScope(null);
        boolean useSiteFilter = accessControlService.isSiteScoped(principal);
        Set<UUID> allowedSiteIds = principal.getAssignedSiteIds();
        boolean useFleetFilter = accessControlService.isFleetScoped(principal);
        Set<UUID> allowedFleetIds = principal.getAssignedFleetIds();

        List<Site> scopedSites = (useSiteFilter && allowedSiteIds.isEmpty())
                ? Collections.emptyList()
                : siteRepository.findScopedSites(
                        orgId,
                        useSiteFilter,
                        useSiteFilter ? allowedSiteIds : DUMMY_IDS
                );

        return new ScopeContext(orgId, useSiteFilter, allowedSiteIds, useFleetFilter, allowedFleetIds, scopedSites);
    }

    private record ScopeContext(
            UUID orgId,
            boolean useSiteFilter,
            Set<UUID> allowedSiteIds,
            boolean useFleetFilter,
            Set<UUID> allowedFleetIds,
            List<Site> scopedSites) {

        boolean emptySiteScope() {
            return useSiteFilter && (allowedSiteIds == null || allowedSiteIds.isEmpty());
        }

        boolean emptyFleetScope() {
            return useFleetFilter && (allowedFleetIds == null || allowedFleetIds.isEmpty());
        }

        boolean emptySessionScope() {
            return emptySiteScope() || emptyFleetScope();
        }

        Collection<UUID> siteParam() {
            return useSiteFilter && allowedSiteIds != null && !allowedSiteIds.isEmpty() ? allowedSiteIds : DUMMY_IDS;
        }

        Collection<UUID> fleetParam() {
            return useFleetFilter && allowedFleetIds != null && !allowedFleetIds.isEmpty() ? allowedFleetIds : DUMMY_IDS;
        }
    }
}
