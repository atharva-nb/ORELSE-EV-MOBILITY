package com.orelse.evmobility.modules.sessions.service;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.sessions.dto.request.StartSessionRequest;
import com.orelse.evmobility.modules.sessions.dto.request.StopSessionRequest;
import com.orelse.evmobility.modules.sessions.dto.response.ChargingSessionResponse;
import com.orelse.evmobility.modules.sessions.dto.response.NetworkEnergyConsumptionResponse;
import com.orelse.evmobility.modules.sessions.dto.response.SessionEnergyResponse;
import com.orelse.evmobility.modules.sessions.dto.response.SessionSummaryResponse;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import com.orelse.evmobility.security.UserPrincipal;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ChargingSessionService {

    ChargingSessionResponse startSession(StartSessionRequest request, UserPrincipal currentUser);

    ChargingSessionResponse stopSession(UUID sessionId, StopSessionRequest request, UserPrincipal currentUser);

    void unlockConnector(UUID sessionId, UserPrincipal currentUser);

    ChargingSessionResponse getSessionById(UUID id);

    SessionSummaryResponse getSessionLiveSummary(UUID id);

    List<ChargingSessionResponse> getActiveSessions();

    PageResponse<ChargingSessionResponse> filterSessions(
            UUID userId, UUID fleetId, UUID siteId, UUID chargerId, UUID connectorId,
            SessionStatus status, Instant startDate, Instant endDate, Pageable pageable);

    SessionEnergyResponse getSessionEnergyConsumption(UUID sessionId);

    NetworkEnergyConsumptionResponse getNetworkEnergyConsumption(UUID siteId, Instant startDate, Instant endDate);
}
