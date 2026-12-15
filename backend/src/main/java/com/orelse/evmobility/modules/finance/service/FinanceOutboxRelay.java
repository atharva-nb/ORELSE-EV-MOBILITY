package com.orelse.evmobility.modules.finance.service;

import com.orelse.evmobility.integration.common.service.LinkHealthService;
import com.orelse.evmobility.integration.finance.client.SouthboundFinanceClient;
import com.orelse.evmobility.integration.finance.dto.FinanceInvoiceCommand;
import com.orelse.evmobility.integration.finance.dto.FinanceInvoiceResult;
import com.orelse.evmobility.integration.outbox.entity.IntegrationOutbox;
import com.orelse.evmobility.integration.outbox.repository.IntegrationOutboxRepository;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.finance.entity.enums.BillingStatus;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import com.orelse.evmobility.modules.notifications.service.NotificationService;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Delivers USAGE_READY outbox events to Finance with the session idempotency key, so a retry can never
 * double-bill. Backoff 1m, 5m, 15m, 1h, 6h, then DEAD with an alert (V3 §6.3).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FinanceOutboxRelay {

    private static final List<Duration> BACKOFF = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
            Duration.ofMinutes(15), Duration.ofHours(1), Duration.ofHours(6));

    private final IntegrationOutboxRepository outboxRepository;
    private final FinanceSyncRepository financeSyncRepository;
    private final SouthboundFinanceClient financeClient;
    private final LinkHealthService linkHealth;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    /** Sends due events. {@code scope} limits which sessions are included (organization scoping for manual runs). */
    @Transactional
    public int dispatchDue(Predicate<ChargingSession> scope) {
        int sent = 0;
        for (IntegrationOutbox event : outboxRepository.findPendingEventsToProcess("PENDING", Instant.now(), PageRequest.of(0, 50))) {
            if (!"SOUTHBOUND_FINANCE".equals(event.getDestination()) || !"USAGE_READY".equals(event.getEventType())) continue;
            FinanceSync sync = financeSyncRepository.findBySessionId(UUID.fromString(event.getAggregateId())).orElse(null);
            if (sync == null || !scope.test(sync.getSession())) continue;
            if (deliver(event, sync)) sent++;
        }
        return sent;
    }

    /** Admin retry of a FAILED/DEAD sync: re-queues it with the same idempotency key. */
    @Transactional
    public void requeue(FinanceSync sync) {
        if (sync.getSyncStatus() != BillingStatus.FAILED && sync.getSyncStatus() != BillingStatus.DEAD) {
            throw new com.orelse.evmobility.exception.ConflictException("Only failed Finance syncs can be retried.");
        }
        List<IntegrationOutbox> events = outboxRepository.findByAggregateTypeAndAggregateId("CHARGING_SESSION", sync.getSession().getId().toString());
        for (IntegrationOutbox e : events) {
            if ("USAGE_READY".equals(e.getEventType())) {
                e.setStatus("PENDING");
                e.setRetryCount(0);
                e.setNextRetryAt(Instant.now());
                outboxRepository.save(e);
            }
        }
        sync.setSyncStatus(BillingStatus.PENDING);
        financeSyncRepository.save(sync);
    }

    private boolean deliver(IntegrationOutbox event, FinanceSync sync) {
        ChargingSession s = sync.getSession();
        FinanceInvoiceResult result;
        try {
            result = financeClient.createInvoice(FinanceInvoiceCommand.builder()
                    .idempotencyKey(sync.getIdempotencyKey())
                    .sessionId(s.getId())
                    .sessionCode(s.getSessionCode())
                    .userId(s.getUser() != null ? s.getUser().getId() : null)
                    .fleetId(s.getFleet() != null ? s.getFleet().getId() : null)
                    .energyKwh(sync.getSubmittedEnergyKwh())
                    .energyCharge(sync.getTotalAmountBilled())
                    .totalAmount(sync.getTotalAmountBilled())
                    .currency(sync.getCurrency())
                    .build());
        } catch (RuntimeException ex) {
            result = FinanceInvoiceResult.failure(ex.getClass().getSimpleName());
        }
        Instant now = Instant.now();
        sync.setSyncAttempts((sync.getSyncAttempts() == null ? 0 : sync.getSyncAttempts()) + 1);
        if (result != null && result.isSuccess()) {
            linkHealth.outboundOk(LinkHealthService.FINANCE);
            event.setStatus("PUBLISHED");
            event.setProcessedAt(now);
            event.setLastError(null);
            sync.setSyncStatus(BillingStatus.ACKNOWLEDGED);
            sync.setLastSyncedAt(now);
            sync.setLastErrorMessage(null);
            if (result.getInvoiceId() != null) {
                sync.setFinanceInvoiceRef(result.getInvoiceId());
                if (sync.getInvoiceStatus() == null) sync.setInvoiceStatus("ISSUED");
            }
            String payment = FinanceStatusMapper.payment(result.getPaymentStatus());
            if (payment != null && sync.getPaymentStatus() == null) sync.setPaymentStatus(payment);
            outboxRepository.save(event);
            financeSyncRepository.save(sync);
            auditLogService.logEvent(null, "FINANCE_RELAY", "SYSTEM_INTEGRATION", null, "FINANCE_USAGE_SUBMITTED", "FINANCE_SYNC",
                    sync.getId().toString(), "SUCCESS", "Usage for " + s.getSessionCode() + " acknowledged by Finance ("
                            + linkHealth.mode(LinkHealthService.FINANCE) + ")", null);
            return true;
        }
        String error = result != null && result.getMessage() != null ? result.getMessage() : "Finance rejected the usage record";
        linkHealth.error(LinkHealthService.FINANCE, error);
        int retries = event.getRetryCount() == null ? 0 : event.getRetryCount();
        event.setRetryCount(retries + 1);
        event.setLastError(error.length() > 1000 ? error.substring(0, 1000) : error);
        sync.setLastErrorMessage(event.getLastError());
        if (retries + 1 >= BACKOFF.size()) {
            event.setStatus("DEAD");
            sync.setSyncStatus(BillingStatus.DEAD);
            notificationService.notifyIntegrationFailure(orgId(s), siteId(s), null, null, "FINANCE_VIEW", "FINANCE_SYNC",
                    sync.getId().toString(), "Finance sync failed: " + s.getSessionCode(),
                    "Usage could not be delivered to Finance after " + BACKOFF.size() + " attempts. An administrator can retry it.");
        } else {
            event.setNextRetryAt(now.plus(BACKOFF.get(retries)));
            sync.setSyncStatus(BillingStatus.FAILED);
        }
        outboxRepository.save(event);
        financeSyncRepository.save(sync);
        return false;
    }

    private static UUID orgId(ChargingSession s) {
        return s.getCharger() != null && s.getCharger().getStation() != null && s.getCharger().getStation().getSite() != null
                && s.getCharger().getStation().getSite().getOrganization() != null
                ? s.getCharger().getStation().getSite().getOrganization().getId() : null;
    }

    private static UUID siteId(ChargingSession s) {
        return s.getCharger() != null && s.getCharger().getStation() != null && s.getCharger().getStation().getSite() != null
                ? s.getCharger().getStation().getSite().getId() : null;
    }
}
