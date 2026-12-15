package com.orelse.evmobility.modules.chargers.mapper;

import com.orelse.evmobility.modules.chargers.dto.response.ConnectorResponse;
import com.orelse.evmobility.modules.chargers.dto.response.TariffPlanResponse;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.TariffReference;
import org.springframework.stereotype.Component;

@Component
public class ConnectorMapper {

    public ConnectorResponse toResponse(Connector connector) {
        if (connector == null) {
            return null;
        }

        TariffPlanResponse tariffResponse = null;
        if (connector.getTariffReference() != null) {
            TariffReference tr = connector.getTariffReference();
            tariffResponse = TariffPlanResponse.builder()
                    .id(tr.getId())
                    .name(tr.getName())
                    .currency(tr.getCurrency())
                    .energyRatePerKwh(tr.getEnergyRatePerKwh())
                    .idleFeePerMinute(tr.getIdleFeePerMinute())
                    .gracePeriodMins(tr.getGracePeriodMins())
                    .isActive(tr.getIsActive())
                    .build();
        }

        return ConnectorResponse.builder()
                .id(connector.getId())
                .chargerId(connector.getCharger() != null ? connector.getCharger().getId() : null)
                .cmsChargerId(connector.getCharger() != null ? connector.getCharger().getCmsChargerId() : null)
                .connectorIndex(connector.getConnectorIndex())
                .type(connector.getType())
                .maxPowerKw(connector.getMaxPowerKw())
                .currentStatus(connector.getCurrentStatus())
                .tariffPlan(tariffResponse)
                .build();
    }
}
