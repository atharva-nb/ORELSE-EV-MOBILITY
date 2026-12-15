package com.orelse.evmobility.modules.audit.service.impl;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.audit.dto.response.AuditLogResponse;
import com.orelse.evmobility.modules.audit.entity.AuditLog;
import com.orelse.evmobility.modules.audit.repository.AuditLogRepository;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditLogServiceImpl implements AuditLogService {

    private static final Pattern SECRET_PATTERN = Pattern.compile(
            "(?i)(password|passwordHash|accessToken|refreshToken|secret|authorization|bearer)\\s*[:=]\\s*[^,}\\s]+"
    );

    private final AuditLogRepository auditLogRepository;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logCurrentActor(String action, String resourceType, String resourceId, String outcome, String details) {
        UserPrincipal principal = extractCurrentPrincipal();
        HttpServletRequest request = extractCurrentRequest();

        logEvent(
                principal != null ? principal.getId() : null,
                principal != null ? principal.getEmail() : "SYSTEM_OR_ANONYMOUS",
                principal != null ? String.join(",", principal.getRoleNames()) : "NONE",
                principal != null ? principal.getOrganizationId() : null,
                action,
                resourceType,
                resourceId,
                outcome,
                details,
                request
        );
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logEvent(
            UUID actorUserId,
            String actorEmail,
            String actorRoles,
            UUID organizationId,
            String action,
            String resourceType,
            String resourceId,
            String outcome,
            String details,
            HttpServletRequest request) {
        try {
            HttpServletRequest effectiveRequest = request != null ? request : extractCurrentRequest();
            String ip = effectiveRequest != null ? resolveClientIp(effectiveRequest) : null;
            String method = effectiveRequest != null ? effectiveRequest.getMethod() : null;
            String path = effectiveRequest != null ? effectiveRequest.getRequestURI() : null;

            AuditLog entry = AuditLog.builder()
                    .actorUserId(actorUserId)
                    .actorEmail(actorEmail)
                    .actorRoles(actorRoles)
                    .organizationId(organizationId)
                    .action(action)
                    .resourceType(resourceType)
                    .resourceId(resourceId)
                    .outcome(outcome)
                    .details(redactSecrets(details))
                    .ipAddress(ip)
                    .httpMethod(method)
                    .requestPath(path)
                    .build();

            auditLogRepository.save(entry);
        } catch (Exception ex) {
            log.warn("Failed to persist audit log event [{}]: {}", action, ex.getMessage());
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logAccessDenied(UserPrincipal principal, String resourceType, String resourceId, String reason, HttpServletRequest request) {
        UserPrincipal effective = principal != null ? principal : extractCurrentPrincipal();
        logEvent(
                effective != null ? effective.getId() : null,
                effective != null ? effective.getEmail() : "ANONYMOUS",
                effective != null ? String.join(",", effective.getRoleNames()) : "NONE",
                effective != null ? effective.getOrganizationId() : null,
                "AUTHORIZATION_DENIED",
                resourceType != null ? resourceType : "API_ENDPOINT",
                resourceId,
                "DENIED",
                reason,
                request
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> searchAuditLogs(
            UUID requestedOrgId,
            UUID actorUserId,
            String action,
            String resourceType,
            String outcome,
            String query,
            Instant startDate,
            Instant endDate,
            Pageable pageable) {

        UserPrincipal principal = extractCurrentPrincipal();
        UUID effectiveOrgId = requestedOrgId;
        if (principal != null && !principal.isSuperAdmin()) {
            if (principal.getOrganizationId() == null) {
                throw new AccessDeniedException("User is not bound to an organization.");
            }
            if (requestedOrgId != null && !requestedOrgId.equals(principal.getOrganizationId())) {
                throw new AccessDeniedException("Cannot inspect audit logs belonging to another organization.");
            }
            effectiveOrgId = principal.getOrganizationId();
        }

        String cleanAction = (action != null && !action.trim().isEmpty())
                ? "%" + action.trim().toLowerCase() + "%"
                : null;
        String cleanQuery = (query != null && !query.trim().isEmpty())
                ? "%" + query.trim().toLowerCase() + "%"
                : null;
        String cleanResource = (resourceType != null && !resourceType.trim().isEmpty())
                ? resourceType.trim().toUpperCase()
                : null;
        String cleanOutcome = (outcome != null && !outcome.trim().isEmpty())
                ? outcome.trim().toUpperCase()
                : null;

        Page<AuditLog> page = auditLogRepository.filterAuditLogs(
                effectiveOrgId,
                actorUserId,
                cleanAction,
                cleanResource,
                cleanOutcome,
                cleanQuery,
                startDate,
                endDate,
                pageable
        );

        return PageResponse.from(page.map(this::toResponse));
    }

    private AuditLogResponse toResponse(AuditLog logEntity) {
        return AuditLogResponse.builder()
                .id(logEntity.getId())
                .actorUserId(logEntity.getActorUserId())
                .actorEmail(logEntity.getActorEmail())
                .actorRoles(logEntity.getActorRoles())
                .organizationId(logEntity.getOrganizationId())
                .action(logEntity.getAction())
                .resourceType(logEntity.getResourceType())
                .resourceId(logEntity.getResourceId())
                .outcome(logEntity.getOutcome())
                .details(logEntity.getDetails())
                .ipAddress(logEntity.getIpAddress())
                .httpMethod(logEntity.getHttpMethod())
                .requestPath(logEntity.getRequestPath())
                .createdAt(logEntity.getCreatedAt())
                .build();
    }

    private UserPrincipal extractCurrentPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
            return principal;
        }
        return null;
    }

    private HttpServletRequest extractCurrentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest();
        }
        return null;
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private String redactSecrets(String input) {
        if (input == null) {
            return null;
        }
        return SECRET_PATTERN.matcher(input).replaceAll("$1=[REDACTED]");
    }
}
