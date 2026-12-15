package com.orelse.evmobility.integration.outbox.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.integration.outbox.entity.IntegrationOutbox;
import com.orelse.evmobility.integration.outbox.repository.IntegrationOutboxRepository;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/integration/outbox")
@RequiredArgsConstructor
@Tag(name = "Integration Outbox", description = "Protected inspection and dispatch of Southbound Finance outbox events")
public class IntegrationOutboxController {

    private final com.orelse.evmobility.modules.finance.service.FinanceOutboxRelay financeOutboxRelay;

    private final IntegrationOutboxRepository outboxRepository;
    private final ChargingSessionRepository sessionRepository;
    private final AccessControlService accessControlService;
    private final AuditLogService auditLogService;

    @GetMapping
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    @Transactional(readOnly = true)
    @Operation(summary = "List outbox integration events within caller's organization scope")
    public ResponseEntity<ApiResponse<List<IntegrationOutbox>>> getOutboxEvents() {
        List<IntegrationOutbox> events = outboxRepository.findAll(Sort.by("createdAt").descending());
        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        if (!principal.isSuperAdmin()) {
            UUID orgId = accessControlService.resolveOrganizationScope(null);
            events = events.stream()
                    .filter(e -> belongsToOrganization(e, orgId))
                    .toList();
        }
        return ResponseEntity.ok(ApiResponse.success(events));
    }

    @PostMapping("/dispatch")
    @PreAuthorize("hasAuthority('FINANCE_SYNC_TRIGGER')")
    @Transactional
    @Operation(summary = "Dispatch pending finance outbox events")
    public ResponseEntity<ApiResponse<Map<String, Object>>> dispatchPendingEvents() {
        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        UUID orgId = principal.isSuperAdmin() ? null : accessControlService.resolveOrganizationScope(null);

        // Delivers due USAGE_READY events to Finance now (the scheduled relay does the same every 30 s).
        // Events are marked PUBLISHED only after Finance acknowledges them.
        int delivered = financeOutboxRelay.dispatchDue(session -> {
            if (principal.isSuperAdmin()) return true;
            return session != null && session.getCharger() != null && session.getCharger().getStation() != null
                    && session.getCharger().getStation().getSite() != null
                    && session.getCharger().getStation().getSite().getOrganization() != null
                    && orgId != null && orgId.equals(session.getCharger().getStation().getSite().getOrganization().getId());
        });

        auditLogService.logCurrentActor(
                "FINANCE_OUTBOX_DISPATCHED",
                "INTEGRATION_OUTBOX",
                "BATCH",
                "SUCCESS",
                "Delivered " + delivered + " usage event(s) to Finance"
        );

        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "status", "DISPATCHED",
                "processedCount", delivered
        )));
    }

    private boolean belongsToOrganization(IntegrationOutbox event, UUID orgId) {
        if (orgId == null) return false;
        if ("CHARGING_SESSION".equalsIgnoreCase(event.getAggregateType())) {
            try {
                UUID sessionId = UUID.fromString(event.getAggregateId());
                return sessionRepository.findById(sessionId)
                        .map(s -> s.getCharger() != null && s.getCharger().getStation() != null
                                && s.getCharger().getStation().getSite() != null
                                && s.getCharger().getStation().getSite().getOrganization() != null
                                && orgId.equals(s.getCharger().getStation().getSite().getOrganization().getId()))
                        .orElse(false);
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }
        return false;
    }
}
