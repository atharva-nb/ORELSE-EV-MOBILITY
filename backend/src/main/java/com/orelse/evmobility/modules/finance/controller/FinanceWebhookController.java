package com.orelse.evmobility.modules.finance.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.integration.common.service.InboundEventService;
import com.orelse.evmobility.integration.common.service.LinkHealthService;
import com.orelse.evmobility.integration.common.service.WebhookGateway;
import com.orelse.evmobility.integration.common.service.WebhookVerifier;
import com.orelse.evmobility.modules.finance.dto.request.FinanceStatusEvent;
import com.orelse.evmobility.modules.finance.dto.request.InvoicePaymentCallbackRequest;
import com.orelse.evmobility.modules.finance.service.FinanceStatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

/** Signed status callbacks from Finance. Invoice, payment, refund and settlement statuses are Finance-owned. */
@RestController
@RequestMapping("/api/v1/integration/finance")
@RequiredArgsConstructor
@Tag(name = "Finance Integration Webhooks", description = "Signed inbound status updates from the Finance platform")
public class FinanceWebhookController {

    private static final String SOURCE = "FINANCE";

    private final WebhookGateway gateway;
    private final InboundEventService inboundEvents;
    private final LinkHealthService linkHealth;
    private final FinanceStatusService statusService;

    @Value("${app.integration.finance.webhook-secret:}")
    private String secret;

    @Value("${app.integration.webhook-window-seconds:300}")
    private long windowSeconds;

    @PostMapping("/status-update")
    @Operation(summary = "Invoice / payment / refund / settlement status update (signed)")
    public ResponseEntity<ApiResponse<Void>> statusUpdate(@RequestHeader(value = WebhookVerifier.TIMESTAMP_HEADER, required = false) String ts,
                                                          @RequestHeader(value = WebhookVerifier.SIGNATURE_HEADER, required = false) String sig,
                                                          @RequestHeader(value = WebhookVerifier.EVENT_ID_HEADER, required = false) String eventId,
                                                          @RequestBody String body) {
        FinanceStatusEvent e = gateway.verifyAndParse(secret, ts, sig, body, Duration.ofSeconds(windowSeconds), FinanceStatusEvent.class);
        return apply(eventId != null ? eventId : e.getEventId(), body, e);
    }

    @PostMapping("/payment-callback")
    @Operation(summary = "Legacy payment callback (signed); mapped onto the status-update contract")
    public ResponseEntity<ApiResponse<Void>> paymentCallback(@RequestHeader(value = WebhookVerifier.TIMESTAMP_HEADER, required = false) String ts,
                                                             @RequestHeader(value = WebhookVerifier.SIGNATURE_HEADER, required = false) String sig,
                                                             @RequestHeader(value = WebhookVerifier.EVENT_ID_HEADER, required = false) String eventId,
                                                             @RequestBody String body) {
        InvoicePaymentCallbackRequest r = gateway.verifyAndParse(secret, ts, sig, body, Duration.ofSeconds(windowSeconds), InvoicePaymentCallbackRequest.class);
        FinanceStatusEvent e = FinanceStatusEvent.builder().financeInvoiceRef(r.getSouthboundInvoiceId())
                .financeTransactionRef(r.getPaymentReferenceId()).paymentStatus(r.getStatus()).amountPaid(r.getAmountPaid()).build();
        return apply(eventId, body, e);
    }

    private ResponseEntity<ApiResponse<Void>> apply(String eventId, String body, FinanceStatusEvent e) {
        linkHealth.inbound(LinkHealthService.FINANCE);
        String key = InboundEventService.eventKey(eventId, "FINANCE_STATUS", body);
        if (!inboundEvents.register(SOURCE, key, "FINANCE_STATUS", body)) {
            return ResponseEntity.ok(ApiResponse.message("Duplicate event ignored"));
        }
        try {
            statusService.apply(e);
        } catch (RuntimeException ex) {
            inboundEvents.markFailed(SOURCE, key, ex.getClass().getSimpleName());
            throw ex;
        }
        return ResponseEntity.ok(ApiResponse.message("Finance status applied"));
    }
}
