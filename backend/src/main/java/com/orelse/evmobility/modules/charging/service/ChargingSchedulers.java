package com.orelse.evmobility.modules.charging.service;

import com.orelse.evmobility.modules.finance.service.FinanceOutboxRelay;
import com.orelse.evmobility.modules.sessions.repository.IdempotencyKeyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/** Session watchdog (V3 §6.3) and Finance outbox relay. Disabled in tests, which call the services directly. */
@Component
@ConditionalOnProperty(name = "app.charging.schedulers.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class ChargingSchedulers {

    private final SessionLifecycleService lifecycle;
    private final FinanceOutboxRelay financeRelay;
    private final IdempotencyKeyRepository idempotencyKeyRepository;

    @Value("${app.charging.start-timeout-seconds:120}")
    private long startTimeoutSeconds;

    @Value("${app.charging.stop-timeout-seconds:300}")
    private long stopTimeoutSeconds;

    @Value("${app.charging.telemetry-silent-minutes:15}")
    private long silentMinutes;

    @Scheduled(fixedDelayString = "${app.charging.watchdog-ms:30000}", initialDelay = 20000)
    public void watchdog() {
        int a = lifecycle.expireStalledStarts(Duration.ofSeconds(startTimeoutSeconds));
        int b = lifecycle.escalateStalledStops(Duration.ofSeconds(stopTimeoutSeconds));
        int c = lifecycle.flagSilentTelemetry(Duration.ofMinutes(silentMinutes));
        if (a + b + c > 0) log.info("Session watchdog: {} start timeouts, {} stop escalations, {} silent sessions", a, b, c);
    }

    @Scheduled(fixedDelayString = "${app.finance.relay-ms:30000}", initialDelay = 25000)
    public void relay() {
        int n = financeRelay.dispatchDue(s -> true);
        if (n > 0) log.info("Finance relay delivered {} usage record(s)", n);
    }

    @Scheduled(fixedDelay = 3600000, initialDelay = 60000)
    @Transactional
    public void purgeIdempotencyKeys() {
        idempotencyKeyRepository.deleteExpired(Instant.now());
    }
}
