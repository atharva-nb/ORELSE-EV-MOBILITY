-- ============================================================================
-- V11: Revocable refresh tokens (Technical Design V3 §8.1, §9.3)
-- Stores only an identifier (JWT "jti") for each issued refresh token, never the
-- token itself. Enables rotation, logout revocation, reuse detection and
-- revoking all sessions when an account is disabled.
-- Refresh tokens issued before this migration carry no jti; they remain usable
-- once until their natural expiry and are then rotated into tracked tokens.
-- ============================================================================

CREATE TABLE IF NOT EXISTS refresh_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    token_id VARCHAR(64) NOT NULL,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    issued_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    revoked_reason VARCHAR(50),
    replaced_by_token_id VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_refresh_tokens_token_id UNIQUE (token_id)
);

CREATE INDEX IF NOT EXISTS idx_refresh_tokens_user ON refresh_tokens(user_id);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_expires ON refresh_tokens(expires_at);
