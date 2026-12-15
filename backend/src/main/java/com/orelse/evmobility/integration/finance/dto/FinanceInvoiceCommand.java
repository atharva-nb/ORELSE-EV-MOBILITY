package com.orelse.evmobility.integration.finance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FinanceInvoiceCommand {

    private String idempotencyKey;
    private UUID sessionId;
    private String sessionCode;
    private UUID userId;
    private String userEmail;
    private UUID fleetId;
    private BigDecimal energyKwh;
    private BigDecimal energyCharge;
    private BigDecimal idleCharge;
    private BigDecimal taxAmount;
    private BigDecimal totalAmount;
    private String currency;
}
