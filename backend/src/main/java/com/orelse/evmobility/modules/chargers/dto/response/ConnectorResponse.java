package com.orelse.evmobility.modules.chargers.dto.response;

import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConnectorResponse {

    private UUID id;
    private UUID chargerId;
    private String cmsChargerId;
    private Integer connectorIndex;
    private ConnectorType type;
    private BigDecimal maxPowerKw;
    private ConnectorStatus currentStatus;
    private TariffPlanResponse tariffPlan;
}
