package com.orelse.evmobility.integration.cms.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CmsRemoteStartResponse {
    private String status;
    private String transactionId;
    private String message;
}
