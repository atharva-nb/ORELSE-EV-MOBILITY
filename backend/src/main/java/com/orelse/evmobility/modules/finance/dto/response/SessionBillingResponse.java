package com.orelse.evmobility.modules.finance.dto.response;

import com.orelse.evmobility.modules.finance.entity.enums.BillingStatus;
import com.orelse.evmobility.modules.finance.entity.enums.ReconciliationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SessionBillingResponse {

    private UUID id;
    private UUID sessionId;
    private String sessionCode;
    private BigDecimal energyCharge;
    private BigDecimal idleCharge;
    private BigDecimal taxAmount;
    private BigDecimal totalAmount;
    private String currency;
    private String idempotencyKey;
    private String southboundInvoiceId;
    private String southboundPaymentId;
    private BillingStatus billingStatus;
    private ReconciliationStatus reconciliationStatus;
    private Instant createdAt;
    /** Usage figures ORELSE submitted (not an invoice). */
    private BigDecimal submittedEnergyKwh;
    private BigDecimal usageAmount;
    /** Finance-reported values only. */
    private BigDecimal finalAmount;
    private BigDecimal collectedAmount;
    private String invoiceStatus;
    private String paymentStatus;
    private String refundStatus;
    private String settlementStatus;
    private String integrationMode;
    private String lastError;
    private Integer syncAttempts;
}
