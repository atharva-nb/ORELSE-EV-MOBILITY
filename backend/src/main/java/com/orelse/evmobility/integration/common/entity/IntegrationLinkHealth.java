package com.orelse.evmobility.integration.common.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

/** Last known contact with an external integration (CMS, FINANCE). One row per integration. */
@Entity
@Table(name = "integration_link_health")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IntegrationLinkHealth {
    @Id
    @Column(name = "integration", length = 30)
    private String integration;

    @Column(name = "mode", nullable = false, length = 20)
    private String mode;

    @Column(name = "last_inbound_at")
    private Instant lastInboundAt;

    @Column(name = "last_outbound_ok_at")
    private Instant lastOutboundOkAt;

    @Column(name = "last_error_at")
    private Instant lastErrorAt;

    @Column(name = "last_error", length = 500)
    private String lastError;
}
