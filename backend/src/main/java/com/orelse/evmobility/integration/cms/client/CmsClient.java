package com.orelse.evmobility.integration.cms.client;

import com.orelse.evmobility.integration.cms.dto.CmsCommandResult;

public interface CmsClient {

    CmsCommandResult remoteStartTransaction(String cmsChargerId, Integer connectorIndex, String idTag);

    CmsCommandResult remoteStopTransaction(String cmsChargerId, String cmsTransactionId);

    CmsCommandResult unlockConnector(String cmsChargerId, Integer connectorIndex);

    CmsCommandResult resetCharger(String cmsChargerId, boolean hardReset);
}
