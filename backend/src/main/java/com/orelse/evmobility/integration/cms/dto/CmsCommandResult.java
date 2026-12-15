package com.orelse.evmobility.integration.cms.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CmsCommandResult {

    private boolean accepted;
    private String transactionId;
    private String statusMessage;
    private String errorCode;

    public static CmsCommandResult success(String transactionId, String message) {
        return CmsCommandResult.builder()
                .accepted(true)
                .transactionId(transactionId)
                .statusMessage(message)
                .build();
    }

    public static CmsCommandResult failure(String errorCode, String message) {
        return CmsCommandResult.builder()
                .accepted(false)
                .errorCode(errorCode)
                .statusMessage(message)
                .build();
    }
}
