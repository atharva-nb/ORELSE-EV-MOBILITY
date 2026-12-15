package com.orelse.evmobility.modules.audit.service;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.audit.dto.response.AuditLogResponse;
import com.orelse.evmobility.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.UUID;

public interface AuditLogService {

    void logCurrentActor(String action, String resourceType, String resourceId, String outcome, String details);

    void logEvent(
            UUID actorUserId,
            String actorEmail,
            String actorRoles,
            UUID organizationId,
            String action,
            String resourceType,
            String resourceId,
            String outcome,
            String details,
            HttpServletRequest request
    );

    void logAccessDenied(UserPrincipal principal, String resourceType, String resourceId, String reason, HttpServletRequest request);

    PageResponse<AuditLogResponse> searchAuditLogs(
            UUID organizationId,
            UUID actorUserId,
            String action,
            String resourceType,
            String outcome,
            String query,
            Instant startDate,
            Instant endDate,
            Pageable pageable
    );
}
