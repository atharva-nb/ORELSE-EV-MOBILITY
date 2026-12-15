package com.orelse.evmobility.modules.energymanagement.service.impl;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.energymanagement.dto.response.DailyEnergyUsageDto;
import com.orelse.evmobility.modules.energymanagement.dto.response.GridCapacityResponse;
import com.orelse.evmobility.modules.energymanagement.dto.response.SiteEnergyUsageResponse;
import com.orelse.evmobility.modules.energymanagement.dto.response.SiteLoadSummaryResponse;
import com.orelse.evmobility.modules.energymanagement.service.EnergyManagementService;
import com.orelse.evmobility.modules.meterreadings.dto.response.MeterReadingResponse;
import com.orelse.evmobility.modules.meterreadings.entity.MeterReading;
import com.orelse.evmobility.modules.meterreadings.mapper.MeterReadingMapper;
import com.orelse.evmobility.modules.meterreadings.repository.MeterReadingRepository;
import com.orelse.evmobility.modules.reports.dto.request.ReportFilterRequest;
import com.orelse.evmobility.modules.reports.dto.response.ReportDataResponse;
import com.orelse.evmobility.modules.reports.service.ReportService;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class EnergyManagementServiceImpl implements EnergyManagementService {

    private final SiteRepository siteRepository;
    private final ChargerRepository chargerRepository;
    private final ChargingSessionRepository sessionRepository;
    private final MeterReadingRepository meterReadingRepository;
    private final MeterReadingMapper meterReadingMapper;
    private final ReportService reportService;
    private final AccessControlService accessControlService;

    @Override
    @Transactional(readOnly = true)
    public SiteLoadSummaryResponse getSiteLoadSummary(UUID siteId) {
        Site site = siteRepository.findById(siteId)
                .orElseThrow(() -> new ResourceNotFoundException("Site", "id", siteId));
        accessControlService.assertSiteAccess(site);
        return buildSiteLoadSummary(site);
    }

    @Override
    @Transactional(readOnly = true)
    public GridCapacityResponse getNetworkGridCapacityOverview() {
        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        UUID orgId = accessControlService.resolveOrganizationScope(null);
        boolean useSiteFilter = accessControlService.isSiteScoped(principal);
        Set<UUID> allowedSiteIds = principal.getAssignedSiteIds();

        List<Site> sites = (useSiteFilter && allowedSiteIds.isEmpty())
                ? Collections.emptyList()
                : siteRepository.findScopedSites(
                        orgId,
                        useSiteFilter,
                        useSiteFilter ? allowedSiteIds : List.of(UUID.randomUUID())
                );

        List<SiteLoadSummaryResponse> siteSummaries = new ArrayList<>();
        BigDecimal totalCapacity = BigDecimal.ZERO;
        BigDecimal totalDraw = BigDecimal.ZERO;

        for (Site site : sites) {
            SiteLoadSummaryResponse summary = buildSiteLoadSummary(site);
            siteSummaries.add(summary);
            totalCapacity = totalCapacity.add(summary.getTotalGridCapacityKw());
            totalDraw = totalDraw.add(summary.getCurrentLoadKw());
        }

        BigDecimal totalHeadroom = totalCapacity.subtract(totalDraw).max(BigDecimal.ZERO);
        double overallPercentage = totalCapacity.compareTo(BigDecimal.ZERO) > 0
                ? totalDraw.divide(totalCapacity, 4, RoundingMode.HALF_UP).multiply(new BigDecimal(100)).doubleValue()
                : 0.0;

        return GridCapacityResponse.builder()
                .totalGridCapacityKw(totalCapacity)
                .totalActivePowerDrawKw(totalDraw)
                .totalAvailableHeadroomKw(totalHeadroom)
                .overallUtilizationPercentage(Math.round(overallPercentage * 100.0) / 100.0)
                .siteLoads(siteSummaries)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public SiteEnergyUsageResponse getSiteEnergyUsage(UUID siteId, Instant startDate, Instant endDate) {
        Site site = siteRepository.findById(siteId)
                .orElseThrow(() -> new ResourceNotFoundException("Site", "id", siteId));
        accessControlService.assertSiteAccess(site);

        UUID orgId = accessControlService.resolveOrganizationScope(null);
        Set<UUID> allowedFleetFilter = accessControlService.resolveAllowedFleetFilter(null);
        boolean useFleetFilter = allowedFleetFilter != null;

        if (useFleetFilter && allowedFleetFilter.isEmpty()) {
            return SiteEnergyUsageResponse.builder()
                    .siteId(site.getId())
                    .siteCode(site.getSiteCode())
                    .siteName(site.getName())
                    .totalGridCapacityKw(site.getTotalGridCapacityKw())
                    .totalEnergyConsumedKwh(BigDecimal.ZERO)
                    .peakPowerRecordedKw(BigDecimal.ZERO)
                    .totalSessionsCount(0)
                    .startDate(startDate)
                    .endDate(endDate)
                    .dailyUsageBreakdown(Collections.emptyList())
                    .build();
        }

        Page<ChargingSession> sessions = sessionRepository.filterScopedSessions(
                orgId,
                false,
                List.of(UUID.randomUUID()),
                useFleetFilter,
                useFleetFilter ? allowedFleetFilter : List.of(UUID.randomUUID()),
                null,
                null,
                null,
                siteId,
                null,
                null,
                null,
                startDate,
                endDate,
                PageRequest.of(0, 500)
        );

        BigDecimal totalEnergy = BigDecimal.ZERO;
        BigDecimal peakPower = BigDecimal.ZERO;
        Map<LocalDate, DailyEnergyUsageDto> dailyMap = new TreeMap<>();

        for (ChargingSession s : sessions.getContent()) {
            totalEnergy = totalEnergy.add(s.getTotalEnergyKwh());
            if (s.getPeakPowerKw() != null && s.getPeakPowerKw().compareTo(peakPower) > 0) {
                peakPower = s.getPeakPowerKw();
            }

            Instant sessionInstant = s.getStartTime() != null ? s.getStartTime() : s.getCreatedAt();
            LocalDate date = sessionInstant.atZone(ZoneId.systemDefault()).toLocalDate();

            DailyEnergyUsageDto daily = dailyMap.computeIfAbsent(date, d -> DailyEnergyUsageDto.builder()
                    .date(d)
                    .energyKwh(BigDecimal.ZERO)
                    .peakPowerKw(BigDecimal.ZERO)
                    .sessionCount(0)
                    .build());

            daily.setEnergyKwh(daily.getEnergyKwh().add(s.getTotalEnergyKwh()));
            daily.setSessionCount(daily.getSessionCount() + 1);
            if (s.getPeakPowerKw() != null && s.getPeakPowerKw().compareTo(daily.getPeakPowerKw()) > 0) {
                daily.setPeakPowerKw(s.getPeakPowerKw());
            }
        }

        return SiteEnergyUsageResponse.builder()
                .siteId(site.getId())
                .siteCode(site.getSiteCode())
                .siteName(site.getName())
                .totalGridCapacityKw(site.getTotalGridCapacityKw())
                .totalEnergyConsumedKwh(totalEnergy)
                .peakPowerRecordedKw(peakPower)
                .totalSessionsCount(sessions.getTotalElements())
                .startDate(startDate)
                .endDate(endDate)
                .dailyUsageBreakdown(new ArrayList<>(dailyMap.values()))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ReportDataResponse getEnergyReport(ReportFilterRequest filter) {
        return reportService.generateEnergyConsumptionReport(filter != null ? filter : new ReportFilterRequest());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MeterReadingResponse> getMeterReadings(UUID sessionId, UUID chargerId, UUID connectorId, Pageable pageable) {
        if (sessionId != null) {
            ChargingSession session = sessionRepository.findById(sessionId)
                    .orElseThrow(() -> new ResourceNotFoundException("ChargingSession", "id", sessionId));
            accessControlService.assertSessionAccess(session);
        }
        if (chargerId != null) {
            Charger charger = chargerRepository.findById(chargerId)
                    .orElseThrow(() -> new ResourceNotFoundException("Charger", "id", chargerId));
            accessControlService.assertChargerAccess(charger);
        }

        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        UUID orgId = accessControlService.resolveOrganizationScope(null);
        boolean useSiteFilter = accessControlService.isSiteScoped(principal);
        Set<UUID> allowedSiteIds = principal.getAssignedSiteIds();

        if (useSiteFilter && allowedSiteIds.isEmpty()) {
            return PageResponse.from(Page.empty(pageable));
        }

        Page<MeterReading> page = meterReadingRepository.filterScopedMeterReadings(
                orgId,
                useSiteFilter,
                useSiteFilter ? allowedSiteIds : List.of(UUID.randomUUID()),
                sessionId,
                chargerId,
                connectorId,
                pageable
        );
        return PageResponse.from(page.map(meterReadingMapper::toResponse));
    }

    private SiteLoadSummaryResponse buildSiteLoadSummary(Site site) {
        List<Charger> chargers = chargerRepository.findBySiteId(site.getId());
        int totalChargers = chargers.size();

        BigDecimal currentLoad = BigDecimal.ZERO;
        int activeSessionsCount = 0;

        List<ChargingSession> activeSessions = sessionRepository.findByStatusIn(List.of(SessionStatus.IN_PROGRESS));
        for (ChargingSession s : activeSessions) {
            if (s.getCharger() != null && s.getCharger().getStation() != null && s.getCharger().getStation().getSite() != null
                    && site.getId().equals(s.getCharger().getStation().getSite().getId())) {
                activeSessionsCount++;
                Optional<MeterReading> latest = meterReadingRepository.findTopBySessionIdOrderByRecordedAtDesc(s.getId());
                if (latest.isPresent()) {
                    currentLoad = currentLoad.add(latest.get().getActivePowerKw());
                }
            }
        }

        BigDecimal capacity = site.getTotalGridCapacityKw();
        BigDecimal availableHeadroom = capacity.subtract(currentLoad).max(BigDecimal.ZERO);
        double loadPercentage = capacity.compareTo(BigDecimal.ZERO) > 0
                ? currentLoad.divide(capacity, 4, RoundingMode.HALF_UP).multiply(new BigDecimal(100)).doubleValue()
                : 0.0;

        return SiteLoadSummaryResponse.builder()
                .siteId(site.getId())
                .siteCode(site.getSiteCode())
                .siteName(site.getName())
                .totalGridCapacityKw(capacity)
                .currentLoadKw(currentLoad)
                .availableHeadroomKw(availableHeadroom)
                .loadPercentage(Math.round(loadPercentage * 100.0) / 100.0)
                .totalChargers(totalChargers)
                .activeChargingSessions(activeSessionsCount)
                .build();
    }
}
