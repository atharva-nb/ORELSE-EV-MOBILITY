package com.orelse.evmobility.integration.cms.adapter;

import com.orelse.evmobility.integration.cms.client.CmsClient;
import com.orelse.evmobility.integration.cms.dto.CmsCommandResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * MOCK ADAPTER FOR CHARGER MANAGEMENT SYSTEM (CMS)
 * ------------------------------------------------
 * This adapter simulates physical EV charger control via the external CMS.
 * It is clearly marked as a mock adapter and will be replaced by the live
 * CMS REST/WebSocket adapter once actual CMS API documentation is provided.
 */
@Component
@ConditionalOnProperty(name = "app.integration.cms.mode", havingValue = "mock", matchIfMissing = true)
@Slf4j
public class MockCmsAdapter implements CmsClient {

    @Override
    public CmsCommandResult remoteStartTransaction(String cmsChargerId, Integer connectorIndex, String idTag) {
        log.warn("[MOCK CMS ADAPTER] Simulating RemoteStartTransaction for charger: {}, connector: {}, idTag: {}",
                cmsChargerId, connectorIndex, idTag);

        // Generate a simulated transaction ID
        String simulatedTransactionId = "CMS-TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return CmsCommandResult.success(simulatedTransactionId, "Command RemoteStart accepted by mock CMS.");
    }

    @Override
    public CmsCommandResult remoteStopTransaction(String cmsChargerId, String cmsTransactionId) {
        log.warn("[MOCK CMS ADAPTER] Simulating RemoteStopTransaction for charger: {}, transactionId: {}",
                cmsChargerId, cmsTransactionId);

        return CmsCommandResult.success(cmsTransactionId, "Command RemoteStop accepted by mock CMS.");
    }

    @Override
    public CmsCommandResult unlockConnector(String cmsChargerId, Integer connectorIndex) {
        log.warn("[MOCK CMS ADAPTER] Simulating UnlockConnector for charger: {}, connector: {}",
                cmsChargerId, connectorIndex);

        return CmsCommandResult.success(null, "Connector unlock command executed by mock CMS.");
    }

    @Override
    public CmsCommandResult resetCharger(String cmsChargerId, boolean hardReset) {
        log.warn("[MOCK CMS ADAPTER] Simulating Reset (hard={}) for charger: {}", hardReset, cmsChargerId);

        return CmsCommandResult.success(null, "Charger reset acknowledged by mock CMS.");
    }
}
