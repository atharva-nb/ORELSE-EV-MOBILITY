package com.orelse.evmobility.modules.charging.service;

import com.orelse.evmobility.integration.common.service.LinkHealthService;
import com.orelse.evmobility.integration.outbox.entity.IntegrationOutbox;
import com.orelse.evmobility.integration.outbox.repository.IntegrationOutboxRepository;
import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.finance.entity.enums.BillingStatus;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Prepares validated usage for Finance once a session is COMPLETED (from a CMS stop event or an operator
 * reconciliation). Writes one finance_syncs mirror row and one outbox event in the same transaction;
 * the outbox relay delivers it. ORELSE never issues invoices, takes payments or processes refunds.
 */
@Service
@RequiredArgsConstructor
public class FinanceUsageService {

    private final FinanceSyncRepository financeSyncRepository;
    private final IntegrationOutboxRepository outboxRepository;
    private final LinkHealthService linkHealth;

    @Transactional
    public void prepareUsage(ChargingSession session) {
        if (financeSyncRepository.findBySessionId(session.getId()).isPresent()) {
            return; // already prepared: one usage record per session
        }
        String key = "SESSION-" + session.getId();
        financeSyncRepository.save(FinanceSync.builder()
                .session(session)
                .submittedEnergyKwh(session.getTotalEnergyKwh())
                .totalAmountBilled(session.getEstimatedAmount()) // usage amount computed by ORELSE; Finance owns the invoice
                .currency(session.getTariffCurrency() != null ? session.getTariffCurrency() : "INR")
                .idempotencyKey(key)
                .syncStatus(BillingStatus.PENDING)
                .integrationMode(linkHealth.mode(LinkHealthService.FINANCE))
                .build());
        outboxRepository.save(IntegrationOutbox.builder()
                .aggregateType("CHARGING_SESSION")
                .aggregateId(session.getId().toString())
                .eventType("USAGE_READY")
                .destination("SOUTHBOUND_FINANCE")
                .idempotencyKey(key)
                .payload(payload(session))
                .status("PENDING")
                .nextRetryAt(Instant.now())
                .build());
    }

    private static String payload(ChargingSession s) {
        return String.format("{\"sessionCode\":\"%s\",\"energyKwh\":%s,\"tariffCode\":%s,\"ratePerKwh\":%s,\"usageAmount\":%s,\"start\":\"%s\",\"stop\":\"%s\"}",
                s.getSessionCode(), s.getTotalEnergyKwh(), quote(s.getTariffCode()), s.getTariffRatePerKwh(),
                s.getEstimatedAmount(), s.getStartTime(), s.getStopTime());
    }

    private static String quote(String v) {
        return v == null ? "null" : "\"" + v.replace("\"", "") + "\"";
    }
}
