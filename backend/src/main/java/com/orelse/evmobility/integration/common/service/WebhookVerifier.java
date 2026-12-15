package com.orelse.evmobility.integration.common.service;

import org.springframework.security.access.AccessDeniedException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Verifies inbound webhooks: HMAC-SHA256 over "{timestamp}.{rawBody}" with the integration's shared secret,
 * sent as {@code X-Webhook-Signature: sha256=<hex>} with {@code X-Webhook-Timestamp: <epoch seconds>}.
 * Fails closed: no secret configured means every webhook is rejected. Timestamps outside the window are
 * rejected (replay protection together with event-id deduplication).
 *
 * The real CMS/Finance signing scheme is not specified yet (decisions D1/D3); this is ORELSE's documented
 * contract until then, and the adapter can be changed without touching business code.
 */
public final class WebhookVerifier {

    public static final String SIGNATURE_HEADER = "X-Webhook-Signature";
    public static final String TIMESTAMP_HEADER = "X-Webhook-Timestamp";
    public static final String EVENT_ID_HEADER = "X-Event-Id";

    private WebhookVerifier() { }

    public static void verify(String secret, String timestampHeader, String signatureHeader, String rawBody, Duration window) {
        if (secret == null || secret.isBlank()) {
            throw new AccessDeniedException("Webhook rejected: no signing secret is configured for this integration.");
        }
        if (timestampHeader == null || signatureHeader == null) {
            throw new AccessDeniedException("Webhook rejected: signature headers missing.");
        }
        long ts;
        try {
            ts = Long.parseLong(timestampHeader.trim());
        } catch (NumberFormatException e) {
            throw new AccessDeniedException("Webhook rejected: invalid timestamp.");
        }
        long skew = Math.abs(Instant.now().getEpochSecond() - ts);
        if (skew > window.getSeconds()) {
            throw new AccessDeniedException("Webhook rejected: timestamp outside the allowed window.");
        }
        String expected = "sha256=" + sign(secret, ts + "." + (rawBody == null ? "" : rawBody));
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signatureHeader.trim().getBytes(StandardCharsets.UTF_8))) {
            throw new AccessDeniedException("Webhook rejected: signature mismatch.");
        }
    }

    public static String sign(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC unavailable", e);
        }
    }

    public static String sha256(String data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((data == null ? "" : data).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
