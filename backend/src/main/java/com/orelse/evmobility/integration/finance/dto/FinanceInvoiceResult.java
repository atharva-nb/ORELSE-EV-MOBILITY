package com.orelse.evmobility.integration.finance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FinanceInvoiceResult {

    private boolean success;
    private String invoiceId;
    private String paymentStatus;
    private String message;

    public static FinanceInvoiceResult success(String invoiceId, String paymentStatus, String message) {
        return FinanceInvoiceResult.builder()
                .success(true)
                .invoiceId(invoiceId)
                .paymentStatus(paymentStatus)
                .message(message)
                .build();
    }

    public static FinanceInvoiceResult failure(String message) {
        return FinanceInvoiceResult.builder()
                .success(false)
                .message(message)
                .build();
    }
}
