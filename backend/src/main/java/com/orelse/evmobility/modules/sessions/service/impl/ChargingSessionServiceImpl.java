package com.orelse.evmobility.modules.sessions.service.impl;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.modules.charging.service.SessionLifecycleService;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.integration.cms.client.CmsClient;
import com.orelse.evmobility.integration.cms.dto.CmsCommandResult;
import com.orelse.evmobility.integration.outbox.entity.IntegrationOutbox;
import com.orelse.evmobility.integration.outbox.repository.IntegrationOutboxRepository;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.auth.entity.User;
import com.orelse.evmobility.modules.auth.repository.UserRepository;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.finance.entity.enums.BillingStatus;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import com.orelse.evmobility.modules.fleets.entity.Fleet;
import com.orelse.evmobility.modules.fleets.repository.FleetRepository;
import com.orelse.evmobility.modules.meterreadings.entity.MeterReading;
import com.orelse.evmobility.modules.meterreadings.repository.MeterReadingRepository;
import com.orelse.evmobility.modules.notifications.service.NotificationService;
import com.orelse.evmobility.modules.sessions.dto.request.StartSessionRequest;
import com.orelse.evmobility.modules.sessions.dto.request.StopSessionRequest;
import com.orelse.evmobility.modules.sessions.dto.response.ChargingSessionResponse;
import com.orelse.evmobility.modules.sessions.dto.response.NetworkEnergyConsumptionResponse;
import com.orelse.evmobility.modules.sessions.dto.response.SessionEnergyResponse;
import com.orelse.evmobility.modules.sessions.dto.response.SessionSummaryResponse;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sessions.entity.enums.AuthMethod;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import com.orelse.evmobility.modules.sessions.entity.enums.StopReason;
import com.orelse.evmobility.modules.sessions.mapper.ChargingSessionMapper;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.modules.sessions.service.ChargingSessionService;
import com.orelse.evmobility.modules.vehicles.entity.Vehicle;
import com.orelse.evmobility.modules.vehicles.repository.VehicleRepository;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChargingSessionServiceImpl implements ChargingSessionService {

    private final ChargingSessionRepository sessionRepository;
    private final ConnectorRepository connectorRepository;
    private final UserRepository userRepository;
    private final VehicleRepository vehicleRepository;
    private final FleetRepository fleetRepository;
    private final MeterReadingRepository meterReadingRepository;
    private final FinanceSyncRepository financeSyncRepository;
    private final IntegrationOutboxRepository outboxRepository;
    private final CmsClient cmsClient;
    private final ChargingSessionMapper sessionMapper;
    private final AccessControlService accessControlService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final SessionLifecycleService lifecycleService;

    @Override
    @Transactional
    public ChargingSessionResponse startSession(StartSessionRequest request, UserPrincipal currentUser) {
        // V3 §6: the lifecycle service validates availability (CMS-confirmed, fresh), sends the remote start with
        // the user's opaque id tag, and leaves the session START_PENDING until the CMS start event arrives.
        ChargingSession session = lifecycleService.requestStart(new SessionLifecycleService.StartCommand(
                request.getConnectorId(), request.getVehicleId(), request.getFleetId(), request.getAuthMethod(), null, false), currentUser);
        return sessionMapper.toResponse(session);
    }

    @Override
    @Transactional
    public ChargingSessionResponse stopSession(UUID sessionId, StopSessionRequest request, UserPrincipal currentUser) {
        // Stop acceptance is not completion: the session stays STOP_PENDING until the CMS stop event.
        ChargingSession session = lifecycleService.requestStop(sessionId,
                request != null && request.getReason() != null ? request.getReason() : StopReason.REMOTE, null, currentUser, false);
        return sessionMapper.toResponse(session);
    }

    @Override
    @Transactional
    public void unlockConnector(UUID sessionId, UserPrincipal currentUser) {
        ChargingSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("ChargingSession", "id", sessionId));
        accessControlService.assertSessionAccess(session);

        cmsClient.unlockConnector(
                session.getCharger().getCmsChargerId(),
                session.getConnector().getConnectorIndex()
        );

        auditLogService.logCurrentActor(
                "CONNECTOR_UNLOCKED",
                "CHARGING_SESSION",
                session.getId().toString(),
                "SUCCESS",
                "Dispatched emergency unlock for charger " + session.getCharger().getCmsChargerId()
                        + " connector " + session.getConnector().getConnectorIndex()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public ChargingSessionResponse getSessionById(UUID id) {
        ChargingSession session = sessionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("ChargingSession", "id", id));
        accessControlService.assertSessionAccess(session);
        return sessionMapper.toResponse(session);
    }

    @Override
    @Transactional(readOnly = true)
    public SessionSummaryResponse getSessionLiveSummary(UUID id) {
        ChargingSession session = sessionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("ChargingSession", "id", id));
        accessControlService.assertSessionAccess(session);

        Optional<MeterReading> latest = meterReadingRepository.findTopBySessionIdOrderByRecordedAtDesc(id);

        BigDecimal currentPower = latest.map(MeterReading::getActivePowerKw).orElse(BigDecimal.ZERO);
        BigDecimal soc = latest.map(MeterReading::getSocPercent).orElse(session.getInitialSocPercent());

        long elapsedSeconds = 0;
        if (session.getStartTime() != null) {
            Instant end = session.getStopTime() != null ? session.getStopTime() : Instant.now();
            elapsedSeconds = Duration.between(session.getStartTime(), end).getSeconds();
        }

        // Estimate from the tariff snapshot taken at start; no fallback rate (null = no published price).
        BigDecimal cost = session.getEstimatedAmount() != null ? session.getEstimatedAmount()
                : com.orelse.evmobility.modules.charging.service.TariffResolver.estimate(session.getTotalEnergyKwh(), session.getTariffRatePerKwh());

        return SessionSummaryResponse.builder()
                .sessionId(session.getId())
                .sessionCode(session.getSessionCode())
                .status(session.getStatus() != null ? session.getStatus().name() : null)
                .activePowerKw(currentPower)
                .energyDeliveredKwh(session.getTotalEnergyKwh())
                .currentSocPercent(soc)
                .elapsedTimeSeconds(elapsedSeconds)
                .estimatedCost(cost)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChargingSessionResponse> getActiveSessions() {
        List<ChargingSessionResponse> open = new ArrayList<>();
        for (SessionStatus st : SessionLifecycleService.OPEN) {
            open.addAll(filterSessions(null, null, null, null, null, st, null, null,
                    PageRequest.of(0, 100, Sort.by("createdAt").descending())).getContent());
        }
        return open;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ChargingSessionResponse> filterSessions(
            UUID userId, UUID fleetId, UUID siteId, UUID chargerId, UUID connectorId,
            SessionStatus status, Instant startDate, Instant endDate, Pageable pageable) {

        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        // Driver-only accounts are limited to their own sessions below and may have no organization.
        UUID orgId = principal.isDriverOnly() ? null : accessControlService.resolveOrganizationScope(null);
        Set<UUID> allowedSiteFilter = accessControlService.resolveAllowedSiteFilter(siteId);
        Set<UUID> allowedFleetFilter = accessControlService.resolveAllowedFleetFilter(fleetId);

        boolean useSiteFilter = allowedSiteFilter != null && siteId == null;
        boolean useFleetFilter = allowedFleetFilter != null && fleetId == null;

        if ((useSiteFilter && allowedSiteFilter.isEmpty()) || (useFleetFilter && allowedFleetFilter.isEmpty())) {
            return PageResponse.from(Page.empty(pageable));
        }

        UUID driverFilter = principal.isDriverOnly() ? principal.getId() : null;

        Page<ChargingSession> page = sessionRepository.filterScopedSessions(
                orgId,
                useSiteFilter,
                useSiteFilter ? allowedSiteFilter : List.of(UUID.randomUUID()),
                useFleetFilter,
                useFleetFilter ? allowedFleetFilter : List.of(UUID.randomUUID()),
                driverFilter,
                userId,
                fleetId,
                siteId,
                chargerId,
                connectorId,
                status,
                startDate,
                endDate,
                pageable
        );
        return PageResponse.from(page.map(sessionMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public SessionEnergyResponse getSessionEnergyConsumption(UUID sessionId) {
        ChargingSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("ChargingSession", "id", sessionId));
        accessControlService.assertSessionAccess(session);

        UUID siteId = null;
        String siteName = "N/A";
        String chargerCmsId = "N/A";
        if (session.getCharger() != null) {
            chargerCmsId = session.getCharger().getCmsChargerId();
            if (session.getCharger().getStation() != null && session.getCharger().getStation().getSite() != null) {
                siteId = session.getCharger().getStation().getSite().getId();
                siteName = session.getCharger().getStation().getSite().getName();
            }
        }

        long durationMins = 0;
        if (session.getStartTime() != null) {
            Instant end = session.getStopTime() != null ? session.getStopTime() : Instant.now();
            durationMins = Duration.between(session.getStartTime(), end).toMinutes();
        }

        return SessionEnergyResponse.builder()
                .sessionId(session.getId())
                .sessionCode(session.getSessionCode())
                .cmsSessionReference(session.getCmsSessionReference())
                .siteId(siteId)
                .siteName(siteName)
                .chargerCmsId(chargerCmsId)
                .connectorIndex(session.getConnector() != null ? session.getConnector().getConnectorIndex() : null)
                .connectorType(session.getConnector() != null ? session.getConnector().getType().name() : "N/A")
                .startMeterKwh(session.getStartMeterKwh())
                .stopMeterKwh(session.getStopMeterKwh())
                .totalEnergyKwh(session.getTotalEnergyKwh())
                .peakPowerKw(session.getPeakPowerKw())
                .durationMinutes(durationMins)
                .initialSocPercent(session.getInitialSocPercent())
                .finalSocPercent(session.getFinalSocPercent())
                .status(session.getStatus().name())
                .startTime(session.getStartTime())
                .stopTime(session.getStopTime())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public NetworkEnergyConsumptionResponse getNetworkEnergyConsumption(UUID siteId, Instant startDate, Instant endDate) {
        UUID orgId = accessControlService.resolveOrganizationScope(null);
        Set<UUID> allowedSiteFilter = accessControlService.resolveAllowedSiteFilter(siteId);
        Set<UUID> allowedFleetFilter = accessControlService.resolveAllowedFleetFilter(null);

        boolean useSiteFilter = allowedSiteFilter != null && siteId == null;
        boolean useFleetFilter = allowedFleetFilter != null;

        if ((useSiteFilter && allowedSiteFilter.isEmpty()) || (useFleetFilter && allowedFleetFilter.isEmpty())) {
            return NetworkEnergyConsumptionResponse.builder()
                    .totalEnergyConsumedKwh(BigDecimal.ZERO)
                    .currentActivePowerDrawKw(BigDecimal.ZERO)
                    .totalSessionsRecorded(0L)
                    .siteId(siteId)
                    .startDate(startDate)
                    .endDate(endDate)
                    .build();
        }

        Collection<UUID> dummy = List.of(UUID.randomUUID());
        BigDecimal energy = sessionRepository.calculateScopedEnergyBySiteAndDateRange(
                orgId,
                useSiteFilter,
                useSiteFilter ? allowedSiteFilter : dummy,
                useFleetFilter,
                useFleetFilter ? allowedFleetFilter : dummy,
                siteId,
                startDate,
                endDate
        );
        BigDecimal currentPower = meterReadingRepository.calculateCurrentScopedActivePowerDraw(
                orgId,
                useSiteFilter,
                useSiteFilter ? allowedSiteFilter : dummy,
                useFleetFilter,
                useFleetFilter ? allowedFleetFilter : dummy
        );
        long count = sessionRepository.filterScopedSessions(
                orgId,
                useSiteFilter,
                useSiteFilter ? allowedSiteFilter : dummy,
                useFleetFilter,
                useFleetFilter ? allowedFleetFilter : dummy,
                null, null, null, siteId, null, null, null, startDate, endDate,
                PageRequest.of(0, 1)
        ).getTotalElements();

        return NetworkEnergyConsumptionResponse.builder()
                .totalEnergyConsumedKwh(energy)
                .currentActivePowerDrawKw(currentPower)
                .totalSessionsRecorded(count)
                .siteId(siteId)
                .startDate(startDate)
                .endDate(endDate)
                .build();
    }
}
