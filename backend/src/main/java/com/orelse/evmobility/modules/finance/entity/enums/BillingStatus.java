package com.orelse.evmobility.modules.finance.entity.enums;

public enum BillingStatus {
    PENDING,
    SUBMITTED,
    INVOICED,
    PAID,
    SYNCED,
    FAILED,
    REFUNDED,
    /** V3 section 8.4: Finance acknowledged the usage record. Invoice/payment status live in their own columns. */
    ACKNOWLEDGED,
    /** Delivery to Finance failed after all retries; needs an admin retry. */
    DEAD
}
