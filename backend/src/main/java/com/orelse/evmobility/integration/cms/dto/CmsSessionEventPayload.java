package com.orelse.evmobility.integration.cms.dto;

import com.orelse.evmobility.modules.sessions.entity.enums.StopReason;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CmsSessionEventPayload {

    @NotBlank(message = "Event type is required (START or STOP)")
    private String eventType;

    @NotBlank(message = "CMS Charger ID is required")
    private String cmsChargerId;

    private Integer connectorIndex;

    @NotBlank(message = "CMS transaction ID is required")
    private String cmsTransactionId;

    private BigDecimal meterReadingKwh;
    private StopReason stopReason;

    /** Opaque id tag the charger was authorized with (needed for sessions started locally at the charger). */
    private String idTag;

    @Builder.Default
    private Instant timestamp = Instant.now();
}
