package com.orelse.evmobility.integration.finance.adapter;

import com.orelse.evmobility.integration.finance.client.SouthboundFinanceClient;
import com.orelse.evmobility.integration.finance.dto.FinanceInvoiceCommand;
import com.orelse.evmobility.integration.finance.dto.FinanceInvoiceResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * MOCK ADAPTER FOR SOUTHBOUND FINANCE PLATFORM
 * ---------------------------------------------
 * This adapter simulates tax invoice generation, customer invoicing, and refunds.
 * It is clearly marked as a mock adapter and will be replaced by the live
 * Southbound Finance REST/ERP client once actual Finance API documentation is available.
 */
@Component
@ConditionalOnProperty(name = "app.integration.finance.mode", havingValue = "mock", matchIfMissing = true)
@Slf4j
public class MockSouthboundFinanceAdapter implements SouthboundFinanceClient {

    @Override
    public FinanceInvoiceResult createInvoice(FinanceInvoiceCommand command) {
        log.warn("[MOCK FINANCE ADAPTER] Simulating Invoice Creation for session: {}, amount: {} {}, idempotencyKey: {}",
                command.getSessionCode(), command.getTotalAmount(), command.getCurrency(), command.getIdempotencyKey());

        String generatedInvoiceId = "INV-SB-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String paymentStatus = command.getFleetId() != null ? "PAID_TERMS" : "PENDING_CAPTURE";

        return FinanceInvoiceResult.success(
                generatedInvoiceId,
                paymentStatus,
                "Invoice generated successfully by mock Southbound Finance engine."
        );
    }

    @Override
    public boolean processRefund(String invoiceId, BigDecimal refundAmount, String reason) {
        log.warn("[MOCK FINANCE ADAPTER] Simulating Refund for invoice: {}, amount: {}, reason: {}",
                invoiceId, refundAmount, reason);
        return true;
    }
}
