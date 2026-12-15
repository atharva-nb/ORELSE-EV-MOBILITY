package com.orelse.evmobility.modules.finance.service;

import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.integration.common.service.LinkHealthService;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.finance.dto.response.SessionBillingResponse;
import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.modules.finance.service.FinanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

/** Finance view for FINANCE_VIEW holders: read-only mirror of Finance-owned statuses, organization-scoped. */
@Service
@RequiredArgsConstructor
public class FinanceOverviewService {

    private final FinanceSyncRepository repository;
    private final FinanceService financeService;
    private final FinanceOutboxRelay relay;
    private final AccessControlService accessControlService;
    private final LinkHealthService linkHealth;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public Map<String, Object> overview() {
        UUID org = accessControlService.resolveOrganizationScope(null);
        Map<String, Integer> sync = new TreeMap<>(), invoice = new TreeMap<>(), payment = new TreeMap<>();
        BigDecimal submitted = BigDecimal.ZERO, invoiced = BigDecimal.ZERO, collected = BigDecimal.ZERO;
        int records = 0, legacy = 0;
        for (FinanceSync f : repository.findAll()) {
            UUID fOrg = f.getSession() != null && f.getSession().getCharger() != null && f.getSession().getCharger().getStation() != null
                    && f.getSession().getCharger().getStation().getSite() != null && f.getSession().getCharger().getStation().getSite().getOrganization() != null
                    ? f.getSession().getCharger().getStation().getSite().getOrganization().getId() : null;
            if (org != null && !org.equals(fOrg)) continue;
            records++;
            if (f.getIntegrationMode() == null) legacy++;
            sync.merge(f.getSyncStatus() != null ? f.getSyncStatus().name() : "UNKNOWN", 1, Integer::sum);
            invoice.merge(f.getInvoiceStatus() != null ? f.getInvoiceStatus() : "NOT_REPORTED", 1, Integer::sum);
            payment.merge(f.getPaymentStatus() != null ? f.getPaymentStatus() : "NOT_REPORTED", 1, Integer::sum);
            if (f.getTotalAmountBilled() != null) submitted = submitted.add(f.getTotalAmountBilled());
            if (f.getFinalAmount() != null) invoiced = invoiced.add(f.getFinalAmount());
            if (f.getCollectedAmount() != null && ("PAID".equals(f.getPaymentStatus()) || "PARTIALLY_PAID".equals(f.getPaymentStatus()))) {
                collected = collected.add(f.getCollectedAmount());
            }
        }
        var recent = financeService.getBillingRecords(null, PageRequest.of(0, 50, Sort.by("createdAt").descending())).getContent();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mode", linkHealth.mode(LinkHealthService.FINANCE));
        out.put("link", linkHealth.state(LinkHealthService.FINANCE));
        out.put("records", records);
        out.put("legacyRecords", legacy);
        out.put("syncStatus", sync);
        out.put("invoiceStatus", invoice);
        out.put("paymentStatus", payment);
        out.put("usageSubmitted", submitted);
        out.put("invoicedByFinance", invoiced);
        out.put("collectedConfirmedByFinance", collected);
        out.put("recent", recent);
        out.put("note", "Usage amounts are ORELSE calculations sent to Finance. Invoiced and collected figures are only what Finance reports.");
        return out;
    }

    @Transactional
    public SessionBillingResponse retry(UUID id) {
        FinanceSync f = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("FinanceSync", "id", id));
        if (f.getSession() != null) accessControlService.assertSessionAccess(f.getSession());
        relay.requeue(f);
        auditLogService.logCurrentActor("FINANCE_SYNC_RETRY", "FINANCE_SYNC", f.getId().toString(), "SUCCESS",
                "Re-queued usage delivery for " + (f.getSession() != null ? f.getSession().getSessionCode() : id));
        return financeService.getBillingRecordById(id);
    }
}
