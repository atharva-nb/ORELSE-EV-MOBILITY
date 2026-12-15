package com.orelse.evmobility.integration.finance.client;

import com.orelse.evmobility.integration.finance.dto.FinanceInvoiceCommand;
import com.orelse.evmobility.integration.finance.dto.FinanceInvoiceResult;

import java.math.BigDecimal;

public interface SouthboundFinanceClient {

    FinanceInvoiceResult createInvoice(FinanceInvoiceCommand command);

    boolean processRefund(String invoiceId, BigDecimal refundAmount, String reason);
}
