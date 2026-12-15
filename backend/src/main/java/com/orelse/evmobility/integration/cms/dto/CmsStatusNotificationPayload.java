package com.orelse.evmobility.integration.cms.dto;

import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CmsStatusNotificationPayload {

    @NotBlank(message = "CMS Charger ID is required")
    private String cmsChargerId;

    @NotNull(message = "Connector index is required")
    private Integer connectorIndex;

    @NotNull(message = "Status is required")
    private ConnectorStatus status;

    private String errorCode;
    private String info;

    @Builder.Default
    private Instant timestamp = Instant.now();
}
