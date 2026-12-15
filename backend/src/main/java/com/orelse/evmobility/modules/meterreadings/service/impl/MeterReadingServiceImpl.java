package com.orelse.evmobility.modules.meterreadings.service.impl;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.meterreadings.dto.request.IngestMeterReadingRequest;
import com.orelse.evmobility.modules.meterreadings.dto.response.MeterReadingResponse;
import com.orelse.evmobility.modules.meterreadings.entity.MeterReading;
import com.orelse.evmobility.modules.meterreadings.mapper.MeterReadingMapper;
import com.orelse.evmobility.modules.meterreadings.repository.MeterReadingRepository;
import com.orelse.evmobility.modules.meterreadings.service.MeterReadingService;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.security.AccessControlService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class MeterReadingServiceImpl implements MeterReadingService {

    private final MeterReadingRepository meterReadingRepository;
    private final ChargingSessionRepository sessionRepository;
    private final ConnectorRepository connectorRepository;
    private final MeterReadingMapper meterReadingMapper;
    private final AccessControlService accessControlService;

    @Override
    @Transactional
    public MeterReadingResponse ingestMeterReading(IngestMeterReadingRequest request) {
        log.debug("Ingesting meter reading for session: {}, power: {} kW, energy: {} kWh",
                request.getSessionId(), request.getActivePowerKw(), request.getEnergyMeterKwh());

        ChargingSession session = sessionRepository.findById(request.getSessionId())
                .orElseThrow(() -> new ResourceNotFoundException("ChargingSession", "id", request.getSessionId()));

        Connector connector = connectorRepository.findById(request.getConnectorId())
                .orElseThrow(() -> new ResourceNotFoundException("Connector", "id", request.getConnectorId()));

        if (accessControlService.isAuthenticatedUser()) {
            accessControlService.assertSessionAccess(session);
        }

        MeterReading reading = MeterReading.builder()
                .session(session)
                .charger(connector.getCharger())
                .connector(connector)
                .recordedAt(request.getRecordedAt() != null ? request.getRecordedAt() : Instant.now())
                .energyMeterKwh(request.getEnergyMeterKwh())
                .activePowerKw(request.getActivePowerKw())
                .currentAmperage(request.getCurrentAmperage())
                .voltage(request.getVoltage())
                .socPercent(request.getSocPercent())
                .build();

        MeterReading saved = meterReadingRepository.save(reading);

        if (request.getActivePowerKw().compareTo(session.getPeakPowerKw()) > 0) {
            session.setPeakPowerKw(request.getActivePowerKw());
        }
        if (request.getSocPercent() != null) {
            session.setFinalSocPercent(request.getSocPercent());
        }
        sessionRepository.save(session);

        return meterReadingMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MeterReadingResponse> getSessionTelemetryHistory(UUID sessionId) {
        ChargingSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("ChargingSession", "id", sessionId));
        accessControlService.assertSessionAccess(session);
        return meterReadingRepository.findBySessionIdOrderByRecordedAtAsc(sessionId).stream()
                .map(meterReadingMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MeterReadingResponse> getPagedSessionTelemetry(UUID sessionId, Pageable pageable) {
        ChargingSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("ChargingSession", "id", sessionId));
        accessControlService.assertSessionAccess(session);
        Page<MeterReading> page = meterReadingRepository.findBySessionIdOrderByRecordedAtDesc(sessionId, pageable);
        return PageResponse.from(page.map(meterReadingMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public MeterReadingResponse getLatestTelemetry(UUID sessionId) {
        ChargingSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("ChargingSession", "id", sessionId));
        accessControlService.assertSessionAccess(session);
        MeterReading reading = meterReadingRepository.findTopBySessionIdOrderByRecordedAtDesc(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("MeterReading", "sessionId", sessionId));
        return meterReadingMapper.toResponse(reading);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal getPeakPowerForSession(UUID sessionId) {
        ChargingSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("ChargingSession", "id", sessionId));
        accessControlService.assertSessionAccess(session);
        BigDecimal peak = meterReadingRepository.findPeakPowerForSession(sessionId);
        return peak != null ? peak : BigDecimal.ZERO;
    }
}
