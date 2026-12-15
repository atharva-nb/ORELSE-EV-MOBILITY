package com.orelse.evmobility.integration.cms.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.integration.cms.dto.CmsMeterValuePayload;
import com.orelse.evmobility.integration.cms.dto.CmsSessionEventPayload;
import com.orelse.evmobility.integration.cms.dto.CmsStatusNotificationPayload;
import com.orelse.evmobility.integration.common.service.InboundEventService;
import com.orelse.evmobility.integration.common.service.LinkHealthService;
import com.orelse.evmobility.integration.common.service.WebhookGateway;
import com.orelse.evmobility.integration.common.service.WebhookVerifier;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.charging.service.CmsEventProcessor;
import com.orelse.evmobility.modules.charging.service.SessionLifecycleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.function.Consumer;

/**
 * Inbound CMS webhooks. Every request must carry a valid HMAC signature and a fresh timestamp; each event is
 * processed at most once (source + event id, or a payload hash when the CMS sends no id).
 */
@RestController
@RequestMapping("/api/v1/integration/cms")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "CMS Integration Webhooks", description = "Signed inbound events from the Charger Management System")
public class CmsWebhookController {

    private static final String SOURCE = "CMS";

    private final WebhookGateway gateway;
    private final InboundEventService inboundEvents;
    private final LinkHealthService linkHealth;
    private final CmsEventProcessor processor;
    private final AuditLogService auditLogService;

    @Value("${app.integration.cms.webhook-secret:}")
    private String secret;

    @Value("${app.integration.webhook-window-seconds:300}")
    private long windowSeconds;

    @PostMapping("/status-notification")
    @Operation(summary = "Connector/charger status change (signed)")
    public ResponseEntity<ApiResponse<Void>> status(@RequestHeader(value = WebhookVerifier.TIMESTAMP_HEADER, required = false) String ts,
                                                    @RequestHeader(value = WebhookVerifier.SIGNATURE_HEADER, required = false) String sig,
                                                    @RequestHeader(value = WebhookVerifier.EVENT_ID_HEADER, required = false) String eventId,
                                                    @RequestBody String body) {
        CmsStatusNotificationPayload p = gateway.verifyAndParse(secret, ts, sig, body, window(), CmsStatusNotificationPayload.class);
        return handle(eventId, "STATUS", body, x -> processor.status(p));
    }

    @PostMapping("/meter-values")
    @Operation(summary = "Meter values for a transaction (signed)")
    public ResponseEntity<ApiResponse<Void>> meter(@RequestHeader(value = WebhookVerifier.TIMESTAMP_HEADER, required = false) String ts,
                                                   @RequestHeader(value = WebhookVerifier.SIGNATURE_HEADER, required = false) String sig,
                                                   @RequestHeader(value = WebhookVerifier.EVENT_ID_HEADER, required = false) String eventId,
                                                   @RequestBody String body) {
        CmsMeterValuePayload p = gateway.verifyAndParse(secret, ts, sig, body, window(), CmsMeterValuePayload.class);
        return handle(eventId, "METER", body, x -> processor.meter(p));
    }

    @PostMapping("/session-event")
    @Operation(summary = "Transaction START/STOP confirmation (signed)")
    public ResponseEntity<ApiResponse<Void>> session(@RequestHeader(value = WebhookVerifier.TIMESTAMP_HEADER, required = false) String ts,
                                                     @RequestHeader(value = WebhookVerifier.SIGNATURE_HEADER, required = false) String sig,
                                                     @RequestHeader(value = WebhookVerifier.EVENT_ID_HEADER, required = false) String eventId,
                                                     @RequestBody String body) {
        CmsSessionEventPayload p = gateway.verifyAndParse(secret, ts, sig, body, window(), CmsSessionEventPayload.class);
        return handle(eventId, "SESSION_" + p.getEventType(), body, x -> processor.session(p, p.getIdTag()));
    }

    private ResponseEntity<ApiResponse<Void>> handle(String eventId, String type, String body, Consumer<Void> work) {
        linkHealth.inbound(LinkHealthService.CMS);
        String key = InboundEventService.eventKey(eventId, type, body);
        if (!inboundEvents.register(SOURCE, key, type, body)) {
            return ResponseEntity.ok(ApiResponse.message("Duplicate event ignored"));
        }
        try {
            work.accept(null);
        } catch (SessionLifecycleService.UnmatchedCmsEventException ex) {
            inboundEvents.markFailed(SOURCE, key, ex.getMessage());
            auditLogService.logEvent(null, "CMS_GATEWAY_WEBHOOK", "SYSTEM_INTEGRATION", null, "CMS_EVENT_UNMATCHED",
                    "INBOUND_EVENT", key.length() > 100 ? key.substring(0, 100) : key, "FAILURE", ex.getMessage(), null);
            // Accepted (so the CMS does not retry forever) but recorded as FAILED for operator review.
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.message("Event recorded for review: " + ex.getMessage()));
        } catch (RuntimeException ex) {
            inboundEvents.markFailed(SOURCE, key, ex.getClass().getSimpleName());
            throw ex;
        }
        return ResponseEntity.ok(ApiResponse.message("Event processed"));
    }

    private Duration window() {
        return Duration.ofSeconds(windowSeconds);
    }
}
