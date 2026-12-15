package com.orelse.evmobility.modules.auth.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** An invitation to activate an account. Only the SHA-256 hash of the token is stored. */
@Entity
@Table(name = "user_invitations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserInvitation extends BaseEntity {

    public static final String PENDING = "PENDING";
    public static final String ACCEPTED = "ACCEPTED";
    public static final String REVOKED = "REVOKED";
    public static final String EXPIRED = "EXPIRED";

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "email", nullable = false)
    private String email;

    @Column(name = "organization_id")
    private UUID organizationId;

    @Column(name = "role_names", nullable = false, length = 500)
    private String roleNames;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Builder.Default
    @Column(name = "status", nullable = false, length = 20)
    private String status = PENDING;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "invited_by")
    private UUID invitedBy;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoked_by")
    private UUID revokedBy;

    public boolean isUsableAt(Instant now) {
        return PENDING.equals(status) && expiresAt.isAfter(now);
    }
}
