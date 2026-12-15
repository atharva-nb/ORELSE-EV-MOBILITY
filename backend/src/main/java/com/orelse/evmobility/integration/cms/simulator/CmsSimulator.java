package com.orelse.evmobility.integration.cms.simulator;

import com.orelse.evmobility.integration.cms.dto.CmsMeterValuePayload;
import com.orelse.evmobility.integration.cms.dto.CmsSessionEventPayload;
import com.orelse.evmobility.integration.cms.dto.CmsStatusNotificationPayload;
import com.orelse.evmobility.integration.common.service.InboundEventService;
import com.orelse.evmobility.integration.common.service.LinkHealthService;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.charging.service.CmsEventProcessor;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * SIMULATED CMS (development only). Stands in for charger behaviour until the real CMS API (decision D1) exists:
 * re-reports each connector's current status, confirms accepted starts/stops a few seconds later and streams
 * meter values. Every event goes through the same processor and dedupe store as real webhooks, under source
 * "CMS_SIMULATOR". It is active only when cms.mode=mock AND cms.simulator.enabled=true; never in production.
 */
@Component
@ConditionalOnExpression("'${app.integration.cms.mode:none}'=='mock' && '${app.integration.cms.simulator.enabled:false}'=='true'")
@RequiredArgsConstructor
@Slf4j
public class CmsSimulator {

    private static final String SOURCE = "CMS_SIMULATOR";
    private static final BigDecimal POWER_KW = new BigDecimal("22.00");

    private final ChargerRepository chargerRepository;
    private final ConnectorRepository connectorRepository;
    private final ChargingSessionRepository sessionRepository;
    private final CmsEventProcessor processor;
    private final InboundEventService inboundEvents;
    private final LinkHealthService linkHealth;
    private final org.springframework.transaction.support.TransactionTemplate tx;

    @Scheduled(fixedDelay = 60000, initialDelay = 5000)
    public void statusHeartbeat() {
        for (Charger charger : chargerRepository.findAll()) {
            for (Connector c : connectorRepository.findByChargerId(charger.getId())) {
                emit("STATUS", charger.getCmsChargerId() + "#" + c.getConnectorIndex(), () -> processor.status(
                        CmsStatusNotificationPayload.builder().cmsChargerId(charger.getCmsChargerId())
                                .connectorIndex(c.getConnectorIndex()).status(c.getCurrentStatus()).timestamp(Instant.now()).build()));
            }
        }
    }

    private record Snap(String id, SessionStatus status, String cms, Integer idx, String tx, String idTag,
                        Instant startRequestedAt, Instant startConfirmedAt, Instant stopRequestedAt, BigDecimal startMeter) { }

    @Scheduled(fixedDelay = 5000, initialDelay = 7000)
    public void sessions() {
        Instant now = Instant.now();
        List<Snap> snaps = tx.execute(st -> sessionRepository.findByStatusIn(
                        List.of(SessionStatus.START_PENDING, SessionStatus.IN_PROGRESS, SessionStatus.STOP_PENDING)).stream()
                .map(s -> new Snap(s.getId().toString(), s.getStatus(), s.getCharger().getCmsChargerId(), s.getConnector().getConnectorIndex(),
                        s.getCmsSessionReference(), s.getCmsIdTag(), s.getStartRequestedAt(), s.getStartConfirmedAt(),
                        s.getStopRequestedAt(), s.getStartMeterKwh()))
                .toList());
        if (snaps == null) return;
        for (Snap s : snaps) {
            if (s.status() == SessionStatus.START_PENDING) {
                if (s.startRequestedAt() == null || s.startRequestedAt().isAfter(now.minusSeconds(3))) continue;
                emit("SESSION_START", s.id(), () -> {
                    processor.status(CmsStatusNotificationPayload.builder().cmsChargerId(s.cms()).connectorIndex(s.idx())
                            .status(ConnectorStatus.CHARGING).timestamp(now).build());
                    processor.session(CmsSessionEventPayload.builder().eventType("START").cmsChargerId(s.cms()).connectorIndex(s.idx())
                            .cmsTransactionId(s.tx()).meterReadingKwh(new BigDecimal("1000.000")).timestamp(now).build(), s.idTag());
                });
                continue;
            }
            if (s.startMeter() == null || s.startConfirmedAt() == null) continue;
            long secs = Duration.between(s.startConfirmedAt(), now).getSeconds();
            BigDecimal meter = s.startMeter().add(POWER_KW.multiply(BigDecimal.valueOf(secs))
                    .divide(BigDecimal.valueOf(3600), 3, RoundingMode.HALF_UP));
            if (s.status() == SessionStatus.STOP_PENDING) {
                if (s.stopRequestedAt() == null || s.stopRequestedAt().isAfter(now.minusSeconds(3))) continue;
                emit("SESSION_STOP", s.id(), () -> {
                    processor.session(CmsSessionEventPayload.builder().eventType("STOP").cmsChargerId(s.cms()).connectorIndex(s.idx())
                            .cmsTransactionId(s.tx()).meterReadingKwh(meter).timestamp(now).build(), s.idTag());
                    processor.status(CmsStatusNotificationPayload.builder().cmsChargerId(s.cms()).connectorIndex(s.idx())
                            .status(ConnectorStatus.AVAILABLE).timestamp(now.plusMillis(1)).build());
                });
            } else {
                emit("METER", s.id() + "@" + now.getEpochSecond(), () -> processor.meter(CmsMeterValuePayload.builder()
                        .cmsChargerId(s.cms()).connectorIndex(s.idx()).cmsTransactionId(s.tx()).timestamp(now)
                        .energyMeterKwh(meter).activePowerKw(POWER_KW).voltage(new BigDecimal("400")).build()));
            }
        }
    }

    private void emit(String type, String id, Runnable work) {
        String key = type + ":" + id + (type.equals("STATUS") ? ":" + Instant.now().getEpochSecond() : "");
        try {
            if (!inboundEvents.register(SOURCE, key, type, key)) return;
            linkHealth.inbound(LinkHealthService.CMS);
            work.run();
        } catch (RuntimeException ex) {
            inboundEvents.markFailed(SOURCE, key, ex.getClass().getSimpleName());
            log.debug("[CMS SIMULATOR] {} failed: {}", type, ex.getMessage());
        }
    }
}
