package com.orelse.evmobility.modules.sessions.mapper;

import com.orelse.evmobility.modules.sessions.dto.response.ChargingSessionResponse;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import org.springframework.stereotype.Component;

@Component
public class ChargingSessionMapper {

    public ChargingSessionResponse toResponse(ChargingSession session) {
        if (session == null) {
            return null;
        }

        String siteName = null;
        String cmsChargerId = null;

        if (session.getCharger() != null) {
            cmsChargerId = session.getCharger().getCmsChargerId();
            if (session.getCharger().getStation() != null && session.getCharger().getStation().getSite() != null) {
                siteName = session.getCharger().getStation().getSite().getName();
            }
        }

        return ChargingSessionResponse.builder()
                .id(session.getId())
                .sessionCode(session.getSessionCode())
                .connectorId(session.getConnector() != null ? session.getConnector().getId() : null)
                .connectorIndex(session.getConnector() != null ? session.getConnector().getConnectorIndex() : null)
                .cmsChargerId(cmsChargerId)
                .siteName(siteName)
                .cmsTransactionId(session.getCmsSessionReference())
                .userId(session.getUser() != null ? session.getUser().getId() : null)
                .userEmail(session.getUser() != null ? session.getUser().getEmail() : null)
                .vehicleId(session.getVehicle() != null ? session.getVehicle().getId() : null)
                .vehicleLicensePlate(session.getVehicle() != null ? session.getVehicle().getLicensePlate() : null)
                .fleetId(session.getFleet() != null ? session.getFleet().getId() : null)
                .fleetCode(session.getFleet() != null ? session.getFleet().getFleetCode() : null)
                .authMethod(session.getAuthMethod())
                .status(session.getStatus())
                .startTime(session.getStartTime())
                .stopTime(session.getStopTime())
                .startMeterKwh(session.getStartMeterKwh())
                .stopMeterKwh(session.getStopMeterKwh())
                .totalEnergyKwh(session.getTotalEnergyKwh())
                .peakPowerKw(session.getPeakPowerKw())
                .initialSocPercent(session.getInitialSocPercent())
                .finalSocPercent(session.getFinalSocPercent())
                .stopReason(session.getStopReason())
                .createdAt(session.getCreatedAt())
                .initiatedBy(session.getInitiatedBy())
                .startRequestedAt(session.getStartRequestedAt())
                .startConfirmedAt(session.getStartConfirmedAt())
                .stopRequestedAt(session.getStopRequestedAt())
                .stopConfirmedAt(session.getStopConfirmedAt())
                .lastEventAt(session.getLastEventAt())
                .livePowerKw(session.getLivePowerKw())
                .estimatedAmount(session.getEstimatedAmount())
                .tariffCode(session.getTariffCode())
                .tariffRatePerKwh(session.getTariffRatePerKwh())
                .currency(session.getTariffCurrency())
                .telemetryStale(session.getTelemetryStale())
                .failureReason(session.getFailureReason())
                .build();
    }
}
