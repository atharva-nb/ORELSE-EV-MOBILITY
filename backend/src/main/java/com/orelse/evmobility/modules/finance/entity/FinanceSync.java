package com.orelse.evmobility.modules.finance.entity;

import com.orelse.evmobility.common.BaseEntity;
import com.orelse.evmobility.modules.finance.entity.enums.BillingStatus;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "finance_syncs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FinanceSync extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false, unique = true)
    private ChargingSession session;

    @Column(name = "finance_transaction_ref", unique = true)
    private String financeTransactionRef;

    @Column(name = "finance_invoice_ref", unique = true)
    private String financeInvoiceRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "sync_status", nullable = false)
    @Builder.Default
    private BillingStatus syncStatus = BillingStatus.PENDING;

    @Column(name = "total_amount_billed", precision = 10, scale = 2)
    private BigDecimal totalAmountBilled;

    @Column(name = "currency", nullable = false, length = 3)
    @Builder.Default
    private String currency = "INR";

    @Column(name = "idempotency_key", nullable = false, unique = true)
    private String idempotencyKey;

    @Column(name = "sync_attempts", nullable = false)
    @Builder.Default
    private Integer syncAttempts = 0;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;

    @Column(name = "last_error_message", columnDefinition = "TEXT")
    private String lastErrorMessage;

    // total_amount_billed above = usage amount ORELSE submitted to Finance (not an invoice, not collected).

    @Column(name = "submitted_energy_kwh", precision = 12, scale = 3)
    private BigDecimal submittedEnergyKwh;

    /** Final invoiced amount, only as reported by Finance. */
    @Column(name = "final_amount", precision = 12, scale = 2)
    private BigDecimal finalAmount;

    /** Amount Finance confirms as paid. The only "collected" figure ORELSE may show. */
    @Column(name = "collected_amount", precision = 12, scale = 2)
    private BigDecimal collectedAmount;

    @Column(name = "invoice_status", length = 30)
    private String invoiceStatus;

    @Column(name = "payment_status", length = 30)
    private String paymentStatus;

    @Column(name = "refund_status", length = 30)
    private String refundStatus;

    @Column(name = "settlement_status", length = 30)
    private String settlementStatus;

    @Column(name = "finance_last_event_at")
    private Instant financeLastEventAt;

    @Column(name = "integration_mode", length = 20)
    private String integrationMode;
}
