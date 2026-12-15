package com.orelse.evmobility.modules.reports.service.impl;

import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import com.orelse.evmobility.modules.fleets.entity.Fleet;
import com.orelse.evmobility.modules.fleets.repository.FleetRepository;
import com.orelse.evmobility.modules.reports.dto.request.ReportFilterRequest;
import com.orelse.evmobility.modules.reports.dto.response.ReportDataResponse;
import com.orelse.evmobility.modules.reports.service.ReportService;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.security.AccessControlService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReportServiceImpl implements ReportService {

    private final ChargingSessionRepository sessionRepository;
    private final FinanceSyncRepository financeSyncRepository;
    private final SiteRepository siteRepository;
    private final FleetRepository fleetRepository;
    private final AccessControlService accessControlService;
    private final AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public ReportDataResponse generateEnergyConsumptionReport(ReportFilterRequest request) {
        log.info("Generating energy consumption report for site: {}, fleet: {}", request.getSiteId(), request.getFleetId());
        List<ChargingSession> sessions = fetchScopedCompletedSessions(request);

        BigDecimal totalEnergy = BigDecimal.ZERO;
        BigDecimal totalRevenue = BigDecimal.ZERO;
        List<Map<String, Object>> records = new ArrayList<>();

        for (ChargingSession s : sessions) {
            totalEnergy = totalEnergy.add(s.getTotalEnergyKwh());

            Optional<FinanceSync> financeOpt = financeSyncRepository.findBySessionId(s.getId());
            BigDecimal sessionAmount = financeOpt.map(FinanceSync::getTotalAmountBilled).orElse(BigDecimal.ZERO);
            totalRevenue = totalRevenue.add(sessionAmount);

            String siteName = "N/A";
            String cmsId = "N/A";
            if (s.getCharger() != null) {
                cmsId = s.getCharger().getCmsChargerId();
                if (s.getCharger().getStation() != null && s.getCharger().getStation().getSite() != null) {
                    siteName = s.getCharger().getStation().getSite().getName();
                }
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("sessionCode", s.getSessionCode());
            row.put("siteName", siteName);
            row.put("vehiclePlate", s.getVehicle() != null ? s.getVehicle().getLicensePlate() : "N/A");
            row.put("fleetName", s.getFleet() != null ? s.getFleet().getCompanyName() : "Private User");
            row.put("energyKwh", s.getTotalEnergyKwh());
            row.put("peakPowerKw", s.getPeakPowerKw());
            row.put("amount", sessionAmount);
            row.put("date", s.getStartTime() != null ? s.getStartTime() : s.getCreatedAt());
            row.put("startTime", s.getStartTime());
            row.put("stopTime", s.getStopTime());
            row.put("chargerCmsId", cmsId);
            row.put("connectorType", s.getConnector() != null ? s.getConnector().getType().name() : "N/A");
            records.add(row);
        }

        long count = records.size();
        BigDecimal avgEnergy = count > 0
                ? totalEnergy.divide(new BigDecimal(count), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        auditLogService.logCurrentActor(
                "REPORT_GENERATED",
                "REPORT",
                "ENERGY_CONSUMPTION_AUDIT",
                "SUCCESS",
                "Generated energy consumption audit covering " + count + " session(s)"
        );

        return ReportDataResponse.builder()
                .reportType("ENERGY_CONSUMPTION_AUDIT")
                .generatedAt(Instant.now())
                .totalSessionsAnalyzed(count)
                .totalEnergyDispensedKwh(totalEnergy)
                .totalRevenueGenerated(totalRevenue)
                .averageEnergyPerSessionKwh(avgEnergy)
                .records(records)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ReportDataResponse generateFleetUtilizationReport(ReportFilterRequest request) {
        log.info("Generating fleet utilization report for fleet: {}", request.getFleetId());
        List<ChargingSession> sessions = fetchScopedCompletedSessions(request);

        BigDecimal totalEnergy = BigDecimal.ZERO;
        BigDecimal totalRevenue = BigDecimal.ZERO;
        List<Map<String, Object>> records = new ArrayList<>();

        for (ChargingSession s : sessions) {
            if (s.getFleet() != null) {
                totalEnergy = totalEnergy.add(s.getTotalEnergyKwh());

                Optional<FinanceSync> financeOpt = financeSyncRepository.findBySessionId(s.getId());
                BigDecimal sessionAmount = financeOpt.map(FinanceSync::getTotalAmountBilled).orElse(BigDecimal.ZERO);
                totalRevenue = totalRevenue.add(sessionAmount);

                String siteName = "N/A";
                if (s.getCharger() != null && s.getCharger().getStation() != null && s.getCharger().getStation().getSite() != null) {
                    siteName = s.getCharger().getStation().getSite().getName();
                }

                Map<String, Object> row = new LinkedHashMap<>();
                row.put("sessionCode", s.getSessionCode());
                row.put("siteName", siteName);
                row.put("fleetCode", s.getFleet().getFleetCode());
                row.put("fleetName", s.getFleet().getCompanyName());
                row.put("fleetCompany", s.getFleet().getCompanyName());
                row.put("vehiclePlate", s.getVehicle() != null ? s.getVehicle().getLicensePlate() : "N/A");
                row.put("driverEmail", s.getUser() != null ? s.getUser().getEmail() : "N/A");
                row.put("energyKwh", s.getTotalEnergyKwh());
                row.put("peakPowerKw", s.getPeakPowerKw());
                row.put("amount", sessionAmount);
                row.put("date", s.getCreatedAt());
                records.add(row);
            }
        }

        long count = records.size();
        BigDecimal avgEnergy = count > 0
                ? totalEnergy.divide(new BigDecimal(count), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        auditLogService.logCurrentActor(
                "REPORT_GENERATED",
                "REPORT",
                "FLEET_UTILIZATION_SUMMARY",
                "SUCCESS",
                "Generated fleet utilization summary covering " + count + " session(s)"
        );

        return ReportDataResponse.builder()
                .reportType("FLEET_UTILIZATION_SUMMARY")
                .generatedAt(Instant.now())
                .totalSessionsAnalyzed(count)
                .totalEnergyDispensedKwh(totalEnergy)
                .totalRevenueGenerated(totalRevenue)
                .averageEnergyPerSessionKwh(avgEnergy)
                .records(records)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ReportDataResponse generateFinancialAuditReport(ReportFilterRequest request) {
        log.info("Generating financial reconciliation audit report");
        List<ChargingSession> sessions = fetchScopedCompletedSessions(request);

        BigDecimal totalRevenue = BigDecimal.ZERO;
        BigDecimal totalEnergy = BigDecimal.ZERO;
        List<Map<String, Object>> records = new ArrayList<>();

        for (ChargingSession s : sessions) {
            totalEnergy = totalEnergy.add(s.getTotalEnergyKwh());

            Optional<FinanceSync> financeOpt = financeSyncRepository.findBySessionId(s.getId());
            BigDecimal sessionAmount = financeOpt.map(FinanceSync::getTotalAmountBilled).orElse(BigDecimal.ZERO);
            totalRevenue = totalRevenue.add(sessionAmount);

            String siteName = "N/A";
            if (s.getCharger() != null && s.getCharger().getStation() != null && s.getCharger().getStation().getSite() != null) {
                siteName = s.getCharger().getStation().getSite().getName();
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("sessionCode", s.getSessionCode());
            row.put("siteName", siteName);
            row.put("vehiclePlate", s.getVehicle() != null ? s.getVehicle().getLicensePlate() : "N/A");
            row.put("fleetName", s.getFleet() != null ? s.getFleet().getCompanyName() : "Private User");
            row.put("energyKwh", s.getTotalEnergyKwh());
            row.put("peakPowerKw", s.getPeakPowerKw());
            row.put("amount", sessionAmount);
            row.put("invoiceRef", financeOpt.map(FinanceSync::getFinanceInvoiceRef).orElse("PENDING"));
            row.put("transactionRef", financeOpt.map(FinanceSync::getFinanceTransactionRef).orElse("N/A"));
            row.put("syncStatus", financeOpt.map(f -> f.getSyncStatus().name()).orElse("PENDING"));
            row.put("date", s.getCreatedAt());
            records.add(row);
        }

        long count = records.size();
        BigDecimal avgEnergy = count > 0
                ? totalEnergy.divide(new BigDecimal(count), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        auditLogService.logCurrentActor(
                "REPORT_GENERATED",
                "REPORT",
                "FINANCIAL_RECONCILIATION_AUDIT",
                "SUCCESS",
                "Generated financial audit report covering " + count + " session(s)"
        );

        return ReportDataResponse.builder()
                .reportType("FINANCIAL_RECONCILIATION_AUDIT")
                .generatedAt(Instant.now())
                .totalSessionsAnalyzed(count)
                .totalEnergyDispensedKwh(totalEnergy)
                .totalRevenueGenerated(totalRevenue)
                .averageEnergyPerSessionKwh(avgEnergy)
                .records(records)
                .build();
    }

    private List<ChargingSession> fetchScopedCompletedSessions(ReportFilterRequest request) {
        UUID orgId = accessControlService.resolveOrganizationScope(null);

        if (request.getSiteId() != null) {
            Site site = siteRepository.findById(request.getSiteId())
                    .orElseThrow(() -> new ResourceNotFoundException("Site", "id", request.getSiteId()));
            accessControlService.assertSiteAccess(site);
        }

        if (request.getFleetId() != null) {
            Fleet fleet = fleetRepository.findById(request.getFleetId())
                    .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", request.getFleetId()));
            accessControlService.assertFleetAccess(fleet);
        }

        Set<UUID> allowedSiteFilter = accessControlService.resolveAllowedSiteFilter(request.getSiteId());
        Set<UUID> allowedFleetFilter = accessControlService.resolveAllowedFleetFilter(request.getFleetId());

        boolean useSiteFilter = allowedSiteFilter != null && request.getSiteId() == null;
        boolean useFleetFilter = allowedFleetFilter != null && request.getFleetId() == null;

        if ((useSiteFilter && allowedSiteFilter.isEmpty()) || (useFleetFilter && allowedFleetFilter.isEmpty())) {
            return Collections.emptyList();
        }

        Collection<UUID> dummy = List.of(UUID.randomUUID());
        List<ChargingSession> list = sessionRepository.findScopedCompletedSessionsForReport(
                orgId,
                useSiteFilter,
                useSiteFilter ? allowedSiteFilter : dummy,
                useFleetFilter,
                useFleetFilter ? allowedFleetFilter : dummy,
                request.getFleetId(),
                request.getSiteId()
        );

        if (request.getStartDate() != null || request.getEndDate() != null) {
            list = list.stream()
                    .filter(s -> request.getStartDate() == null || !s.getCreatedAt().isBefore(request.getStartDate()))
                    .filter(s -> request.getEndDate() == null || !s.getCreatedAt().isAfter(request.getEndDate()))
                    .toList();
        }
        return list;
    }
}
