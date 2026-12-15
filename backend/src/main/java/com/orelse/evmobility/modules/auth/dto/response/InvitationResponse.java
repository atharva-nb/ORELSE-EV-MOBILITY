package com.orelse.evmobility.modules.auth.dto.response;

import java.time.Instant;
import java.util.UUID;

public record InvitationResponse(
        UUID id,
        UUID userId,
        String email,
        String fullName,
        UUID organizationId,
        String organizationName,
        String roleNames,
        String status,
        Instant expiresAt,
        Instant createdAt,
        Instant acceptedAt,
        Instant revokedAt,
        UUID invitedBy,
        /** Present only in the response that creates or re-issues the invitation; never stored or logged. */
        String activationToken) {}
