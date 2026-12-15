package com.orelse.evmobility.modules.finance.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Status update pushed by Finance (ORELSE's documented contract until the Finance API is specified, D3).
 * Identifies the record by the idempotency key ORELSE sent, or by Finance's invoice reference.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FinanceStatusEvent {
    private String eventId;
    private String idempotencyKey;
    private String financeInvoiceRef;
    private String financeTransactionRef;
    private String invoiceStatus;
    private String paymentStatus;
    private String refundStatus;
    private String settlementStatus;
    private BigDecimal finalAmount;
    private BigDecimal amountPaid;
    private Instant occurredAt;
}
