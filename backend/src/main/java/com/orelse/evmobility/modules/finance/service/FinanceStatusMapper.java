package com.orelse.evmobility.modules.finance.service;

import java.util.Locale;
import java.util.Set;

/** Normalizes statuses reported by Finance. Unknown values are kept out rather than guessed. */
public final class FinanceStatusMapper {

    public static final Set<String> INVOICE = Set.of("DRAFT", "ISSUED", "CANCELLED", "CREDITED");
    public static final Set<String> PAYMENT = Set.of("PENDING", "PAID", "PARTIALLY_PAID", "FAILED", "REFUNDED", "ON_ACCOUNT");
    public static final Set<String> REFUND = Set.of("REQUESTED", "PROCESSING", "COMPLETED", "REJECTED");
    public static final Set<String> SETTLEMENT = Set.of("PENDING", "SETTLED", "FAILED");

    private FinanceStatusMapper() { }

    public static String payment(String raw) {
        if (raw == null) return null;
        String v = raw.trim().toUpperCase(Locale.ROOT);
        return switch (v) {
            case "PENDING_CAPTURE", "UNPAID", "DUE" -> "PENDING";
            case "PAID_TERMS" -> "ON_ACCOUNT";
            default -> PAYMENT.contains(v) ? v : null;
        };
    }

    public static String normalize(String raw, Set<String> allowed) {
        if (raw == null) return null;
        String v = raw.trim().toUpperCase(Locale.ROOT);
        return allowed.contains(v) ? v : null;
    }
}
