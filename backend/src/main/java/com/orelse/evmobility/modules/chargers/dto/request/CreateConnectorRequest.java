package com.orelse.evmobility.modules.chargers.dto.request;

import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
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
public class CreateConnectorRequest {

    @NotNull(message = "Charger ID is required")
    private UUID chargerId;

    @NotNull(message = "Connector index is required (e.g. 1 or 2)")
    @Positive
    private Integer connectorIndex;

    @NotNull(message = "Connector type is required (e.g. CCS2, TYPE_2)")
    private ConnectorType type;

    @NotNull(message = "Max power is required")
    @Positive
    private BigDecimal maxPowerKw;

    private UUID tariffPlanId;
}
