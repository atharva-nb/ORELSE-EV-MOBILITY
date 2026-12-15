package com.orelse.evmobility.modules.audit.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditLogResponse {

    private UUID id;
    private UUID actorUserId;
    private String actorEmail;
    private String actorRoles;
    private UUID organizationId;
    private String action;
    private String resourceType;
    private String resourceId;
    private String outcome;
    private String details;
    private String ipAddress;
    private String httpMethod;
    private String requestPath;
    private Instant createdAt;
}
