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
public class ConnectorStatusSummaryDto {

    private UUID connectorId;
    private Integer connectorIndex;
    private ConnectorType type;
    private ConnectorStatus currentStatus;
    private BigDecimal maxPowerKw;
    private String tariffCode;
}
