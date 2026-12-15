package com.orelse.evmobility.modules.chargers.mapper;

import com.orelse.evmobility.modules.chargers.dto.response.ChargerResponse;
import com.orelse.evmobility.modules.chargers.dto.response.ConnectorResponse;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ChargerMapper {

    private final ConnectorMapper connectorMapper;

    public ChargerResponse toResponse(Charger charger) {
        if (charger == null) {
            return null;
        }

        UUID siteId = null;
        String siteName = null;

        if (charger.getStation() != null && charger.getStation().getSite() != null) {
            siteId = charger.getStation().getSite().getId();
            siteName = charger.getStation().getSite().getName();
        }

        List<ConnectorResponse> connectorResponses = charger.getConnectors() != null
                ? charger.getConnectors().stream().map(connectorMapper::toResponse).toList()
                : Collections.emptyList();

        return ChargerResponse.builder()
                .id(charger.getId())
                .siteId(siteId)
                .siteName(siteName)
                .cmsChargerId(charger.getCmsChargerId())
                .serialNumber(charger.getSerialNumber())
                .vendor(charger.getVendor())
                .model(charger.getModel())
                .firmwareVersion(charger.getFirmwareVersion())
                .maxPowerOutputKw(charger.getMaxPowerOutputKw())
                .powerType(charger.getPowerType())
                .connectivityStatus(charger.getConnectivityStatus())
                .lastHeartbeatAt(charger.getLastHeartbeatAt())
                .connectors(connectorResponses)
                .createdAt(charger.getCreatedAt())
                .build();
    }
}
