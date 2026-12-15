package com.orelse.evmobility.modules.finance.service.impl;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.integration.finance.client.SouthboundFinanceClient;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.notifications.service.NotificationService;
import com.orelse.evmobility.modules.finance.dto.request.InvoicePaymentCallbackRequest;
import com.orelse.evmobility.modules.finance.dto.request.ProcessRefundRequest;
import com.orelse.evmobility.modules.finance.dto.response.SessionBillingResponse;
import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.finance.entity.enums.BillingStatus;
import com.orelse.evmobility.modules.finance.entity.enums.ReconciliationStatus;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import com.orelse.evmobility.modules.finance.service.FinanceService;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.security.AccessControlService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class FinanceServiceImpl implements FinanceService {

    private final FinanceSyncRepository financeSyncRepository;
    private final SouthboundFinanceClient financeClient;
    private final AccessControlService accessControlService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final com.orelse.evmobility.modules.finance.service.FinanceStatusService financeStatusService;

    @Override
    @Transactional(readOnly = true)
    public SessionBillingResponse getBillingRecordById(UUID id) {
        FinanceSync record = financeSyncRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("FinanceSync", "id", id));
        if (record.getSession() != null) {
            accessControlService.assertSessionAccess(record.getSession());
        }
        return mapToResponse(record);
    }

    @Override
    @Transactional(readOnly = true)
    public SessionBillingResponse getBillingRecordBySessionId(UUID sessionId) {
        FinanceSync record = financeSyncRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("FinanceSync", "sessionId", sessionId));
        if (record.getSession() != null) {
            accessControlService.assertSessionAccess(record.getSession());
        }
        return mapToResponse(record);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SessionBillingResponse> getBillingRecords(BillingStatus status, Pageable pageable) {
        UUID orgId = accessControlService.resolveOrganizationScope(null);
        Page<FinanceSync> page = financeSyncRepository.findScopedBillingRecords(orgId, status, pageable);
        return PageResponse.from(page.map(this::mapToResponse));
    }

    @Override
    @Transactional
    public void processPaymentCallback(InvoicePaymentCallbackRequest request) {
        financeStatusService.apply(com.orelse.evmobility.modules.finance.dto.request.FinanceStatusEvent.builder()
                .financeInvoiceRef(request.getSouthboundInvoiceId()).financeTransactionRef(request.getPaymentReferenceId())
                .paymentStatus(request.getStatus()).amountPaid(request.getAmountPaid()).build());
    }

    @Override
    @Transactional
    public SessionBillingResponse processRefund(UUID billingRecordId, ProcessRefundRequest request) {
        FinanceSync record = financeSyncRepository.findById(billingRecordId)
                .orElseThrow(() -> new ResourceNotFoundException("FinanceSync", "id", billingRecordId));
        if (record.getSession() != null) {
            accessControlService.assertSessionAccess(record.getSession());
        }
        auditLogService.logCurrentActor("FINANCE_REFUND_REFUSED", "FINANCE_SYNC", record.getId().toString(), "DENIED",
                "Refunds are processed in the Finance platform; ORELSE only displays the refund status Finance reports");
        throw new com.orelse.evmobility.exception.ConflictException(
                "Refunds are handled in the Finance platform. Its refund status will appear here once Finance reports it.");
    }

    private UUID resolveSessionOrgId(ChargingSession session) {
        if (session == null || session.getCharger() == null || session.getCharger().getStation() == null
                || session.getCharger().getStation().getSite() == null
                || session.getCharger().getStation().getSite().getOrganization() == null) {
            return null;
        }
        return session.getCharger().getStation().getSite().getOrganization().getId();
    }

    private UUID resolveSessionSiteId(ChargingSession session) {
        if (session == null || session.getCharger() == null || session.getCharger().getStation() == null
                || session.getCharger().getStation().getSite() == null) {
            return null;
        }
        return session.getCharger().getStation().getSite().getId();
    }

    private SessionBillingResponse mapToResponse(FinanceSync record) {
        return SessionBillingResponse.builder()
                .id(record.getId())
                .sessionId(record.getSession() != null ? record.getSession().getId() : null)
                .sessionCode(record.getSession() != null ? record.getSession().getSessionCode() : null)
                .energyCharge(record.getTotalAmountBilled())
                .idleCharge(null)
                .taxAmount(null)
                .totalAmount(record.getTotalAmountBilled())
                .currency(record.getCurrency())
                .idempotencyKey(record.getIdempotencyKey())
                .southboundInvoiceId(record.getFinanceInvoiceRef())
                .southboundPaymentId(record.getFinanceTransactionRef())
                .billingStatus(record.getSyncStatus())
                .reconciliationStatus(record.getSyncStatus() == BillingStatus.PAID || record.getSyncStatus() == BillingStatus.SYNCED
                        || record.getSyncStatus() == BillingStatus.ACKNOWLEDGED
                        ? ReconciliationStatus.MATCHED : ReconciliationStatus.UNRECONCILED)
                .submittedEnergyKwh(record.getSubmittedEnergyKwh())
                .usageAmount(record.getTotalAmountBilled())
                .finalAmount(record.getFinalAmount())
                .collectedAmount(record.getCollectedAmount())
                .invoiceStatus(record.getInvoiceStatus())
                .paymentStatus(record.getPaymentStatus())
                .refundStatus(record.getRefundStatus())
                .settlementStatus(record.getSettlementStatus())
                .integrationMode(record.getIntegrationMode())
                .lastError(record.getLastErrorMessage())
                .syncAttempts(record.getSyncAttempts())
                .createdAt(record.getCreatedAt())
                .build();
    }
}
