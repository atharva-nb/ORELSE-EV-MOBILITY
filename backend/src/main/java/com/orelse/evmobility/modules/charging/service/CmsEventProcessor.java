package com.orelse.evmobility.modules.charging.service;

import com.orelse.evmobility.integration.cms.dto.CmsMeterValuePayload;
import com.orelse.evmobility.integration.cms.dto.CmsSessionEventPayload;
import com.orelse.evmobility.integration.cms.dto.CmsStatusNotificationPayload;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.enums.ChargerStatus;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.notifications.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;

/**
 * Applies verified, de-duplicated CMS events. Connector status comes only from here (CMS is the authority);
 * session status changes are delegated to {@link SessionLifecycleService}.
 */
@Service
@RequiredArgsConstructor
public class CmsEventProcessor {

    private final ChargerRepository chargerRepository;
    private final ConnectorRepository connectorRepository;
    private final SessionLifecycleService lifecycle;
    private final NotificationService notificationService;

    @Transactional
    public void status(CmsStatusNotificationPayload p) {
        Instant at = p.getTimestamp() != null ? p.getTimestamp() : Instant.now();
        Charger charger = chargerRepository.findByCmsChargerId(p.getCmsChargerId())
                .orElseThrow(() -> new SessionLifecycleService.UnmatchedCmsEventException("Status for an unknown charger"));
        heartbeat(charger, at);
        if (p.getConnectorIndex() == null || p.getConnectorIndex() == 0) {
            if (p.getStatus() == ConnectorStatus.FAULTED) charger.setConnectivityStatus(ChargerStatus.FAULTED);
            chargerRepository.save(charger);
            return;
        }
        Connector connector = connectorRepository.findByCmsChargerIdAndIndex(p.getCmsChargerId(), p.getConnectorIndex())
                .orElseThrow(() -> new SessionLifecycleService.UnmatchedCmsEventException("Status for an unknown connector"));
        if (connector.getCmsStatusAt() != null && at.isBefore(connector.getCmsStatusAt())) {
            return; // older than what we already hold
        }
        ConnectorStatus previous = connector.getCurrentStatus();
        connector.setCurrentStatus(p.getStatus());
        connector.setCmsStatusAt(at);
        connectorRepository.save(connector);
        if (p.getStatus() == ConnectorStatus.FAULTED && previous != ConnectorStatus.FAULTED) {
            notificationService.notifyConnectorFault(connector, "CMS reported the connector FAULTED"
                    + (p.getErrorCode() != null ? " (" + p.getErrorCode() + ")" : "") + ".");
        }
    }

    @Transactional
    public void meter(CmsMeterValuePayload p) {
        Instant at = p.getTimestamp() != null ? p.getTimestamp() : Instant.now();
        chargerRepository.findByCmsChargerId(p.getCmsChargerId()).ifPresent(c -> heartbeat(c, at));
        lifecycle.onMeterValues(p.getCmsChargerId(), p.getConnectorIndex(), p.getCmsTransactionId(), at,
                p.getEnergyMeterKwh(), p.getActivePowerKw(), p.getCurrentAmperage(), p.getVoltage(), p.getSocPercent());
    }

    @Transactional
    public void session(CmsSessionEventPayload p, String idTag) {
        Instant at = p.getTimestamp() != null ? p.getTimestamp() : Instant.now();
        chargerRepository.findByCmsChargerId(p.getCmsChargerId()).ifPresent(c -> heartbeat(c, at));
        String type = p.getEventType() == null ? "" : p.getEventType().trim().toUpperCase(Locale.ROOT);
        switch (type) {
            case "START" -> lifecycle.onStartConfirmed(p.getCmsChargerId(), p.getConnectorIndex(), p.getCmsTransactionId(),
                    p.getMeterReadingKwh(), at, idTag);
            case "STOP" -> lifecycle.onStopConfirmed(p.getCmsChargerId(), p.getConnectorIndex(), p.getCmsTransactionId(),
                    p.getMeterReadingKwh(), at, p.getStopReason());
            default -> throw new IllegalArgumentException("Unsupported CMS session event type");
        }
    }

    private void heartbeat(Charger charger, Instant at) {
        if (charger.getLastHeartbeatAt() == null || at.isAfter(charger.getLastHeartbeatAt())) {
            charger.setLastHeartbeatAt(at);
        }
        if (charger.getConnectivityStatus() == ChargerStatus.OFFLINE) charger.setConnectivityStatus(ChargerStatus.ONLINE);
        chargerRepository.save(charger);
    }
}
