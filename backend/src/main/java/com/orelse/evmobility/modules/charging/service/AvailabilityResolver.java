package com.orelse.evmobility.modules.charging.service;

import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.enums.ChargerStatus;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/**
 * The single place that turns CMS-reported state into what drivers and operators see (V3 §5.1).
 * AVAILABLE is shown only when the CMS confirmed it recently; anything older is STALE, and a down
 * CMS link or a connector that never reported is UNKNOWN.
 */
@Component
public class AvailabilityResolver {

    public enum Display { AVAILABLE, OCCUPIED, FAULTED, OFFLINE, UNAVAILABLE, STALE, UNKNOWN }

    private static final Set<ConnectorStatus> OCCUPIED = Set.of(ConnectorStatus.PREPARING, ConnectorStatus.CHARGING,
            ConnectorStatus.SUSPENDED_EV, ConnectorStatus.SUSPENDED_EVSE, ConnectorStatus.FINISHING, ConnectorStatus.RESERVED);

    @Value("${app.integration.cms.status-fresh-minutes:5}")
    private long freshMinutes = 5;

    @Value("${app.integration.cms.offline-after-minutes:10}")
    private long offlineAfterMinutes = 10;

    public Display resolve(Connector connector, boolean hasOpenSession, String cmsLinkState) {
        return resolve(connector, hasOpenSession, cmsLinkState, Instant.now());
    }

    public Display resolve(Connector connector, boolean hasOpenSession, String cmsLinkState, Instant now) {
        Charger charger = connector.getCharger();
        if (!"UP".equals(cmsLinkState)) return Display.UNKNOWN;
        if (Boolean.TRUE.equals(connector.getOpsBlocked())) return Display.UNAVAILABLE;
        if (charger != null && charger.getConnectivityStatus() == ChargerStatus.FAULTED) return Display.FAULTED;
        boolean heartbeatOld = charger == null || charger.getLastHeartbeatAt() == null
                || charger.getLastHeartbeatAt().isBefore(now.minus(Duration.ofMinutes(offlineAfterMinutes)));
        if (charger == null || charger.getConnectivityStatus() == ChargerStatus.OFFLINE || heartbeatOld) return Display.OFFLINE;
        if (connector.getCmsStatusAt() == null) return Display.UNKNOWN;
        ConnectorStatus s = connector.getCurrentStatus();
        if (s == ConnectorStatus.FAULTED) return Display.FAULTED;
        if (hasOpenSession || OCCUPIED.contains(s)) return Display.OCCUPIED;
        if (s == ConnectorStatus.UNAVAILABLE) return Display.UNAVAILABLE;
        if (s == ConnectorStatus.AVAILABLE) {
            return connector.getCmsStatusAt().isBefore(now.minus(Duration.ofMinutes(freshMinutes))) ? Display.STALE : Display.AVAILABLE;
        }
        return Display.UNKNOWN;
    }
}
