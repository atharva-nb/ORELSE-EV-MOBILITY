-- ============================================================================
-- V15: Invitation-based user activation (owner decision before Phase 4).
-- An invited user is created disabled (status INVITED) with an unusable password.
-- The invitee sets their own password with a single-use, expiring token.
-- Only the SHA-256 hash of the token is stored; the token itself is never persisted.
-- Additive only: no existing table or row is changed.
-- ============================================================================

CREATE TABLE IF NOT EXISTS user_invitations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    email           VARCHAR(255) NOT NULL,
    organization_id UUID         REFERENCES organizations(id) ON DELETE SET NULL,
    role_names      VARCHAR(500) NOT NULL,
    token_hash      VARCHAR(64)  NOT NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    expires_at      TIMESTAMPTZ  NOT NULL,
    invited_by      UUID         REFERENCES users(id) ON DELETE SET NULL,
    accepted_at     TIMESTAMPTZ,
    revoked_at      TIMESTAMPTZ,
    revoked_by      UUID         REFERENCES users(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    version         BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uq_user_invitations_token_hash UNIQUE (token_hash),
    CONSTRAINT chk_user_invitations_token_hash CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT chk_user_invitations_status CHECK (status IN ('PENDING', 'ACCEPTED', 'REVOKED', 'EXPIRED'))
);

-- At most one usable invitation per user.
CREATE UNIQUE INDEX IF NOT EXISTS uq_user_invitations_pending_user
    ON user_invitations (user_id) WHERE status = 'PENDING';
CREATE INDEX IF NOT EXISTS idx_user_invitations_org ON user_invitations (organization_id);
CREATE INDEX IF NOT EXISTS idx_user_invitations_status_expiry ON user_invitations (status, expires_at);
