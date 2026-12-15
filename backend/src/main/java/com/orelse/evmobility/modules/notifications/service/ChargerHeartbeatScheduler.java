package com.orelse.evmobility.modules.notifications.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.notifications.heartbeat-monitor.enabled", havingValue = "true", matchIfMissing = false)
@RequiredArgsConstructor
@Slf4j
public class ChargerHeartbeatScheduler {

    private final NotificationService notificationService;

    @Scheduled(fixedDelayString = "${app.notifications.heartbeat-monitor.poll-ms:60000}")
    public void monitorHeartbeatTimeouts() {
        log.debug("Running scheduled charger heartbeat timeout scan");
        notificationService.scanOfflineChargers();
    }
}
