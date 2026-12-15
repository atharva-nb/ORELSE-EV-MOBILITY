package com.orelse.evmobility.modules.chargers.service;

import com.orelse.evmobility.modules.chargers.dto.request.CreateConnectorRequest;
import com.orelse.evmobility.modules.chargers.dto.response.ConnectorResponse;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;

import java.util.List;
import java.util.UUID;

public interface ConnectorService {

    ConnectorResponse createConnector(CreateConnectorRequest request);

    ConnectorResponse getConnectorById(UUID id);

    List<ConnectorResponse> getConnectorsByChargerId(UUID chargerId);

    void updateConnectorStatus(UUID id, ConnectorStatus newStatus);

    void updateStatusByCmsChargerId(String cmsChargerId, Integer connectorIndex, ConnectorStatus newStatus);

    ConnectorResponse setOpsBlock(UUID id, boolean blocked, String reason);
}
