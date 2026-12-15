-- V17: CMS charging lifecycle, Finance mirror, driver (B2C) data. Phases 5-7 of Technical Design V3.
-- Additive only: new tables and nullable/defaulted columns. No existing row is changed or deleted.

-- ---------------------------------------------------------------- connectors / sites / tariffs
ALTER TABLE connectors ADD COLUMN cms_status_at    TIMESTAMPTZ;
ALTER TABLE connectors ADD COLUMN ops_blocked      BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE connectors ADD COLUMN ops_block_reason VARCHAR(500);

ALTER TABLE sites ADD COLUMN is_public     BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE sites ADD COLUMN opening_hours VARCHAR(200);
ALTER TABLE sites ADD COLUMN amenities     VARCHAR(500);
CREATE INDEX idx_sites_public_status ON sites (is_public, status);
CREATE INDEX idx_sites_lat_lng ON sites (latitude, longitude);

-- Driver-facing price validity window. NULL = open-ended. DISCOM tariff profiles are never used here.
ALTER TABLE tariff_references ADD COLUMN valid_from TIMESTAMPTZ;
ALTER TABLE tariff_references ADD COLUMN valid_to   TIMESTAMPTZ;
ALTER TABLE tariff_references ADD CONSTRAINT chk_tariff_validity CHECK (valid_to IS NULL OR valid_from IS NULL OR valid_to > valid_from);

-- ---------------------------------------------------------------- sessions
ALTER TABLE charging_sessions ADD COLUMN initiated_by       VARCHAR(20) NOT NULL DEFAULT 'ORELSE';
ALTER TABLE charging_sessions ADD COLUMN start_requested_at TIMESTAMPTZ;
ALTER TABLE charging_sessions ADD COLUMN start_confirmed_at TIMESTAMPTZ;
ALTER TABLE charging_sessions ADD COLUMN stop_requested_at  TIMESTAMPTZ;
ALTER TABLE charging_sessions ADD COLUMN stop_confirmed_at  TIMESTAMPTZ;
ALTER TABLE charging_sessions ADD COLUMN last_event_at      TIMESTAMPTZ;
ALTER TABLE charging_sessions ADD COLUMN live_power_kw      NUMERIC(8, 2);
ALTER TABLE charging_sessions ADD COLUMN estimated_amount   NUMERIC(12, 2);
ALTER TABLE charging_sessions ADD COLUMN tariff_code        VARCHAR(50);
ALTER TABLE charging_sessions ADD COLUMN tariff_rate_per_kwh NUMERIC(10, 2);
ALTER TABLE charging_sessions ADD COLUMN tariff_currency    VARCHAR(3);
ALTER TABLE charging_sessions ADD COLUMN telemetry_stale    BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE charging_sessions ADD COLUMN failure_reason     VARCHAR(100);
ALTER TABLE charging_sessions ADD COLUMN cms_id_tag         VARCHAR(64);
ALTER TABLE charging_sessions ADD CONSTRAINT chk_sessions_initiated_by CHECK (initiated_by IN ('ORELSE', 'CMS_LOCAL'));

-- At most one open session per connector (verified: no existing duplicates before this migration).
CREATE UNIQUE INDEX uq_sessions_open_connector ON charging_sessions (connector_id)
    WHERE status IN ('REQUESTED', 'STARTING', 'START_PENDING', 'IN_PROGRESS', 'STOPPING', 'STOP_PENDING');
CREATE INDEX idx_sessions_status_start ON charging_sessions (status, start_time);

CREATE TABLE session_commands (
    id               UUID PRIMARY KEY,
    session_id       UUID NOT NULL REFERENCES charging_sessions (id),
    command_type     VARCHAR(20) NOT NULL,
    status           VARCHAR(20) NOT NULL,
    cms_command_id   VARCHAR(100),
    requested_by     UUID REFERENCES users (id),
    sent_at          TIMESTAMPTZ NOT NULL,
    response_at      TIMESTAMPTZ,
    response_message VARCHAR(500),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    version          BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_session_commands_type CHECK (command_type IN ('START', 'STOP', 'UNLOCK', 'RESET')),
    CONSTRAINT chk_session_commands_status CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'TIMEOUT', 'UNKNOWN'))
);
CREATE INDEX idx_session_commands_session ON session_commands (session_id);

CREATE TABLE session_status_history (
    id          UUID PRIMARY KEY,
    session_id  UUID NOT NULL REFERENCES charging_sessions (id),
    from_status VARCHAR(30),
    to_status   VARCHAR(30) NOT NULL,
    cause       VARCHAR(20) NOT NULL,
    detail      VARCHAR(500),
    at          TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_session_history_cause CHECK (cause IN ('DRIVER', 'OPERATOR', 'CMS_EVENT', 'SCHEDULER', 'SYSTEM'))
);
CREATE INDEX idx_session_history_session ON session_status_history (session_id, at);

-- Inbound webhook deduplication and replay protection (CMS and Finance).
CREATE TABLE inbound_events (
    id                UUID PRIMARY KEY,
    source            VARCHAR(30) NOT NULL,
    external_event_id VARCHAR(200) NOT NULL,
    event_type        VARCHAR(50) NOT NULL,
    payload_hash      VARCHAR(64) NOT NULL,
    received_at       TIMESTAMPTZ NOT NULL,
    status            VARCHAR(20) NOT NULL,
    error             VARCHAR(500),
    CONSTRAINT uq_inbound_events UNIQUE (source, external_event_id),
    CONSTRAINT chk_inbound_events_status CHECK (status IN ('PROCESSED', 'IGNORED', 'FAILED'))
);

-- Request idempotency for start/stop.
CREATE TABLE idempotency_keys (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL REFERENCES users (id),
    idem_key        VARCHAR(100) NOT NULL,
    endpoint        VARCHAR(100) NOT NULL,
    resource_id     UUID,
    created_at      TIMESTAMPTZ NOT NULL,
    expires_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_idempotency_user_key UNIQUE (user_id, idem_key, endpoint)
);
CREATE INDEX idx_idempotency_expires ON idempotency_keys (expires_at);

-- Global CMS link health (one row per integration).
CREATE TABLE integration_link_health (
    integration         VARCHAR(30) PRIMARY KEY,
    mode                VARCHAR(20) NOT NULL,
    last_inbound_at     TIMESTAMPTZ,
    last_outbound_ok_at TIMESTAMPTZ,
    last_error_at       TIMESTAMPTZ,
    last_error          VARCHAR(500)
);

-- ---------------------------------------------------------------- outbox
ALTER TABLE integration_outbox ADD COLUMN idempotency_key VARCHAR(150);
ALTER TABLE integration_outbox ADD COLUMN last_error      VARCHAR(1000);
CREATE UNIQUE INDEX uq_outbox_idempotency ON integration_outbox (idempotency_key) WHERE idempotency_key IS NOT NULL;

-- ---------------------------------------------------------------- finance mirror (Finance owns invoice/payment/refund)
-- total_amount_billed keeps its column name but means "usage amount submitted to Finance" (V3 §8.4).
-- It becomes nullable: with no published tariff ORELSE submits energy only and Finance prices it (no fallback rate).
ALTER TABLE finance_syncs ALTER COLUMN total_amount_billed DROP NOT NULL;
ALTER TABLE finance_syncs ADD COLUMN submitted_energy_kwh  NUMERIC(12, 3);
ALTER TABLE finance_syncs ADD COLUMN final_amount          NUMERIC(12, 2);
ALTER TABLE finance_syncs ADD COLUMN collected_amount      NUMERIC(12, 2);
ALTER TABLE finance_syncs ADD COLUMN invoice_status        VARCHAR(30);
ALTER TABLE finance_syncs ADD COLUMN payment_status        VARCHAR(30);
ALTER TABLE finance_syncs ADD COLUMN refund_status         VARCHAR(30);
ALTER TABLE finance_syncs ADD COLUMN settlement_status     VARCHAR(30);
ALTER TABLE finance_syncs ADD COLUMN finance_last_event_at TIMESTAMPTZ;
ALTER TABLE finance_syncs ADD COLUMN integration_mode      VARCHAR(20);

-- ---------------------------------------------------------------- drivers
CREATE TABLE driver_profiles (
    id                  UUID PRIMARY KEY,
    user_id             UUID NOT NULL UNIQUE REFERENCES users (id),
    default_vehicle_id  UUID REFERENCES vehicles (id),
    location_consent_at TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    version             BIGINT NOT NULL DEFAULT 0
);

-- Opaque identifier sent to the CMS instead of any internal user id.
CREATE TABLE driver_auth_tokens (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users (id),
    token_type  VARCHAR(10) NOT NULL,
    cms_id_tag  VARCHAR(64) NOT NULL UNIQUE,
    status      VARCHAR(20) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    version     BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_driver_tokens_type CHECK (token_type IN ('APP', 'RFID')),
    CONSTRAINT chk_driver_tokens_status CHECK (status IN ('ACTIVE', 'REVOKED'))
);
CREATE INDEX idx_driver_tokens_user ON driver_auth_tokens (user_id);

CREATE TABLE driver_favourites (
    id         UUID PRIMARY KEY,
    user_id    UUID NOT NULL REFERENCES users (id),
    site_id    UUID NOT NULL REFERENCES sites (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_driver_favourites UNIQUE (user_id, site_id)
);

-- B2C vehicles belong to a driver; VIN is optional for private cars (unique when present: the existing UNIQUE stays).
ALTER TABLE vehicles ADD COLUMN owner_user_id UUID REFERENCES users (id);
ALTER TABLE vehicles ALTER COLUMN vin DROP NOT NULL;
CREATE INDEX idx_vehicles_owner ON vehicles (owner_user_id);
