package com.orelse.evmobility.integration.common.service;

import com.orelse.evmobility.integration.common.entity.IntegrationLinkHealth;
import com.orelse.evmobility.integration.common.repository.IntegrationLinkHealthRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/** Tracks the last contact with CMS / Finance so the UI never presents stale data as live. */
@Service
@RequiredArgsConstructor
public class LinkHealthService {

    public static final String CMS = "CMS";
    public static final String FINANCE = "FINANCE";

    private final IntegrationLinkHealthRepository repository;

    @Value("${app.integration.cms.mode:none}")
    private String cmsMode;

    @Value("${app.integration.finance.mode:none}")
    private String financeMode;

    @Value("${app.integration.cms.link-down-after-minutes:15}")
    private long linkDownAfterMinutes;

    /** CMS: SIMULATED / LIVE / NOT_CONFIGURED. Finance: MOCK / LIVE / NOT_CONFIGURED. */
    public String mode(String integration) {
        String m = normalize(CMS.equals(integration) ? cmsMode : financeMode);
        return FINANCE.equals(integration) && "SIMULATED".equals(m) ? "MOCK" : m;
    }

    /** SIMULATED / MOCK in development, NOT_CONFIGURED when no adapter exists. Never "LIVE" without a real adapter. */
    public static String normalize(String mode) {
        if (mode == null) return "NOT_CONFIGURED";
        return switch (mode.trim().toLowerCase()) {
            case "mock", "simulated", "simulator" -> "SIMULATED";
            case "live" -> "LIVE";
            default -> "NOT_CONFIGURED";
        };
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void inbound(String integration) {
        IntegrationLinkHealth h = row(integration);
        h.setLastInboundAt(Instant.now());
        repository.save(h);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void outboundOk(String integration) {
        IntegrationLinkHealth h = row(integration);
        h.setLastOutboundOkAt(Instant.now());
        repository.save(h);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void error(String integration, String message) {
        IntegrationLinkHealth h = row(integration);
        h.setLastErrorAt(Instant.now());
        h.setLastError(message == null ? null : message.substring(0, Math.min(500, message.length())));
        repository.save(h);
    }

    /** UP when any successful contact happened within the window; DOWN otherwise (statuses then show UNKNOWN). */
    @Transactional(readOnly = true)
    public String state(String integration) {
        if ("NOT_CONFIGURED".equals(mode(integration))) return "NOT_CONFIGURED";
        IntegrationLinkHealth h = repository.findById(integration).orElse(null);
        if (h == null) return "DOWN";
        Instant last = latest(h.getLastInboundAt(), h.getLastOutboundOkAt());
        return last != null && last.isAfter(Instant.now().minus(Duration.ofMinutes(linkDownAfterMinutes))) ? "UP" : "DOWN";
    }

    @Transactional(readOnly = true)
    public IntegrationLinkHealth snapshot(String integration) {
        return repository.findById(integration).orElse(IntegrationLinkHealth.builder().integration(integration).mode(mode(integration)).build());
    }

    private IntegrationLinkHealth row(String integration) {
        IntegrationLinkHealth h = repository.findById(integration)
                .orElseGet(() -> IntegrationLinkHealth.builder().integration(integration).build());
        h.setMode(mode(integration));
        return h;
    }

    private static Instant latest(Instant a, Instant b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.isAfter(b) ? a : b;
    }
}
