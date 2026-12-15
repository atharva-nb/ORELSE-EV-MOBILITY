package com.orelse.evmobility.modules.chargers.dto.response;

import com.orelse.evmobility.modules.chargers.entity.enums.ChargerStatus;
import com.orelse.evmobility.modules.chargers.entity.enums.PowerType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChargerResponse {

    private UUID id;
    private UUID siteId;
    private String siteName;
    private String cmsChargerId;
    private String serialNumber;
    private String vendor;
    private String model;
    private String firmwareVersion;
    private BigDecimal maxPowerOutputKw;
    private PowerType powerType;
    private ChargerStatus connectivityStatus;
    private Instant lastHeartbeatAt;
    private List<ConnectorResponse> connectors;
    private Instant createdAt;
}
