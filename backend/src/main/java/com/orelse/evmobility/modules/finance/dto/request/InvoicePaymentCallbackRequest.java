package com.orelse.evmobility.modules.finance.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoicePaymentCallbackRequest {

    @NotBlank(message = "Southbound invoice ID is required")
    private String southboundInvoiceId;

    @NotBlank(message = "Payment reference ID is required")
    private String paymentReferenceId;

    @NotBlank(message = "Payment status is required (e.g. PAID, FAILED)")
    private String status;

    private BigDecimal amountPaid;
}
