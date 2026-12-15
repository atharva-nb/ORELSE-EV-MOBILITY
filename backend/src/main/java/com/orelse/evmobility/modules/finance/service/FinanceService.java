package com.orelse.evmobility.modules.finance.service;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.finance.dto.request.InvoicePaymentCallbackRequest;
import com.orelse.evmobility.modules.finance.dto.request.ProcessRefundRequest;
import com.orelse.evmobility.modules.finance.dto.response.SessionBillingResponse;
import com.orelse.evmobility.modules.finance.entity.enums.BillingStatus;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface FinanceService {

    SessionBillingResponse getBillingRecordById(UUID id);

    SessionBillingResponse getBillingRecordBySessionId(UUID sessionId);

    PageResponse<SessionBillingResponse> getBillingRecords(BillingStatus status, Pageable pageable);

    void processPaymentCallback(InvoicePaymentCallbackRequest request);

    SessionBillingResponse processRefund(UUID billingRecordId, ProcessRefundRequest request);
}
