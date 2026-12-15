package com.orelse.evmobility.modules.finance.service;

import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.finance.dto.request.FinanceStatusEvent;
import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** Applies Finance-reported statuses to the ORELSE mirror. Finance is the only source of these values. */
@Service
@RequiredArgsConstructor
public class FinanceStatusService {

    private final FinanceSyncRepository repository;
    private final AuditLogService auditLogService;
    private final com.orelse.evmobility.modules.notifications.service.NotificationService notificationService;

    @Transactional
    public FinanceSync apply(FinanceStatusEvent e) {
        FinanceSync sync = (e.getIdempotencyKey() != null ? repository.findByIdempotencyKey(e.getIdempotencyKey()) : java.util.Optional.<FinanceSync>empty())
                .or(() -> e.getFinanceInvoiceRef() != null ? repository.findByFinanceInvoiceRef(e.getFinanceInvoiceRef()) : java.util.Optional.empty())
                .orElseThrow(() -> new ResourceNotFoundException("FinanceSync", "reference", "finance event"));
        Instant at = e.getOccurredAt() != null ? e.getOccurredAt() : Instant.now();
        if (sync.getFinanceLastEventAt() != null && at.isBefore(sync.getFinanceLastEventAt())) {
            return sync; // out-of-order: an older Finance event never overwrites a newer one
        }
        sync.setFinanceLastEventAt(at);
        if (e.getFinanceInvoiceRef() != null && sync.getFinanceInvoiceRef() == null) sync.setFinanceInvoiceRef(e.getFinanceInvoiceRef());
        if (e.getFinanceTransactionRef() != null) sync.setFinanceTransactionRef(e.getFinanceTransactionRef());
        String inv = FinanceStatusMapper.normalize(e.getInvoiceStatus(), FinanceStatusMapper.INVOICE);
        if (inv != null) sync.setInvoiceStatus(inv);
        String pay = FinanceStatusMapper.payment(e.getPaymentStatus());
        boolean newlyFailed = "FAILED".equals(pay) && !"FAILED".equals(sync.getPaymentStatus());
        if (pay != null) sync.setPaymentStatus(pay);
        String ref = FinanceStatusMapper.normalize(e.getRefundStatus(), FinanceStatusMapper.REFUND);
        if (ref != null) sync.setRefundStatus(ref);
        String set = FinanceStatusMapper.normalize(e.getSettlementStatus(), FinanceStatusMapper.SETTLEMENT);
        if (set != null) sync.setSettlementStatus(set);
        if (e.getFinalAmount() != null) sync.setFinalAmount(e.getFinalAmount());
        // "Collected" only from a Finance-confirmed payment.
        if (("PAID".equals(pay) || "PARTIALLY_PAID".equals(pay)) && e.getAmountPaid() != null) {
            sync.setCollectedAmount(e.getAmountPaid());
        }
        FinanceSync saved = repository.save(sync);
        if (newlyFailed) {
            var site = saved.getSession() != null && saved.getSession().getCharger() != null && saved.getSession().getCharger().getStation() != null
                    ? saved.getSession().getCharger().getStation().getSite() : null;
            notificationService.notifyIntegrationFailure(site != null && site.getOrganization() != null ? site.getOrganization().getId() : null,
                    site != null ? site.getId() : null, null, null, "FINANCE_VIEW", "FINANCE_SYNC", saved.getId().toString(),
                    "Finance reported a failed payment: " + saved.getFinanceInvoiceRef(),
                    "Finance reported the payment for this invoice as FAILED.");
        }
        auditLogService.logEvent(null, "SOUTHBOUND_FINANCE_WEBHOOK", "SYSTEM_INTEGRATION", null, "FINANCE_STATUS_RECEIVED",
                "FINANCE_SYNC", saved.getId().toString(), "SUCCESS",
                "invoice=" + saved.getInvoiceStatus() + " payment=" + saved.getPaymentStatus() + " refund=" + saved.getRefundStatus(), null);
        return saved;
    }
}
