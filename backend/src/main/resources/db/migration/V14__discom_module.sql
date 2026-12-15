-- V14: DISCOM management (Phase 3; Technical Design V3 §4 and §8.7). Additive only: new tables,
-- no change to existing rows. All DISCOM-specific vocabularies (connection types, consumer
-- categories, request types, meter types, document types) are data in discom_config_codes, so no
-- state's rules are hard-coded. Tariff profiles are reference data for cost reporting only and are
-- never used to price driver charging.

CREATE TABLE discoms (
    id              UUID PRIMARY KEY,
    code            VARCHAR(30)  NOT NULL,
    name            VARCHAR(200) NOT NULL,
    legal_name      VARCHAR(255),
    state_code      VARCHAR(5)   NOT NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    contact_email   VARCHAR(255),
    contact_phone   VARCHAR(30),
    website         VARCHAR(255),
    organization_id UUID REFERENCES organizations (id),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version         BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_discoms_code UNIQUE (code),
    CONSTRAINT chk_discoms_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_discoms_code CHECK (code ~ '^[A-Z0-9_-]{2,30}$')
);
CREATE INDEX idx_discoms_state ON discoms (state_code);

CREATE TABLE discom_regions (
    id         UUID PRIMARY KEY,
    discom_id  UUID NOT NULL REFERENCES discoms (id),
    parent_id  UUID REFERENCES discom_regions (id),
    level      VARCHAR(20)  NOT NULL,
    code       VARCHAR(40)  NOT NULL,
    name       VARCHAR(200) NOT NULL,
    active     BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version    BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_discom_regions_code UNIQUE (discom_id, code),
    CONSTRAINT chk_discom_regions_level CHECK (level IN ('ZONE', 'CIRCLE', 'DIVISION', 'SUBDIVISION')),
    CONSTRAINT chk_discom_regions_parent CHECK (parent_id IS NULL OR parent_id <> id)
);
CREATE INDEX idx_discom_regions_parent ON discom_regions (parent_id);

CREATE TABLE discom_region_pincodes (
    id         UUID PRIMARY KEY,
    region_id  UUID NOT NULL REFERENCES discom_regions (id),
    pincode    VARCHAR(6) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version    BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_discom_region_pincode UNIQUE (region_id, pincode),
    CONSTRAINT chk_discom_region_pincode CHECK (pincode ~ '^[1-9][0-9]{5}$')
);
CREATE INDEX idx_discom_region_pincodes_pincode ON discom_region_pincodes (pincode);

CREATE TABLE discom_officers (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users (id),
    discom_id   UUID NOT NULL REFERENCES discoms (id),
    designation VARCHAR(120),
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version     BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_discom_officers_user_discom UNIQUE (user_id, discom_id)
);

-- An officer's scope: the listed regions and all their descendants.
CREATE TABLE discom_officer_regions (
    id         UUID PRIMARY KEY,
    officer_id UUID NOT NULL REFERENCES discom_officers (id),
    region_id  UUID NOT NULL REFERENCES discom_regions (id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version    BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_discom_officer_region UNIQUE (officer_id, region_id)
);
CREATE INDEX idx_discom_officer_regions_region ON discom_officer_regions (region_id);

CREATE TABLE discom_config_codes (
    id         UUID PRIMARY KEY,
    discom_id  UUID NOT NULL REFERENCES discoms (id),
    code_type  VARCHAR(30)  NOT NULL,
    code       VARCHAR(50)  NOT NULL,
    label      VARCHAR(200) NOT NULL,
    active     BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version    BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_discom_config_code UNIQUE (discom_id, code_type, code),
    CONSTRAINT chk_discom_config_code_type CHECK (code_type IN
        ('CONNECTION_TYPE', 'CONSUMER_CATEGORY', 'REQUEST_TYPE', 'METER_TYPE', 'DOCUMENT_TYPE'))
);

-- One integration configuration per DISCOM. Only the MANUAL adapter exists; credential_ref names an
-- environment/secret-manager key and never holds a secret value.
CREATE TABLE discom_integration_configs (
    id                  UUID PRIMARY KEY,
    discom_id           UUID NOT NULL REFERENCES discoms (id),
    adapter_type        VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    credential_ref      VARCHAR(120),
    notes               VARCHAR(500),
    credential_rotated_at TIMESTAMP WITH TIME ZONE,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version             BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_discom_integration_config UNIQUE (discom_id),
    CONSTRAINT chk_discom_adapter_type CHECK (adapter_type IN ('MANUAL', 'DOCUMENT', 'REST')),
    CONSTRAINT chk_discom_credential_ref CHECK (credential_ref IS NULL OR credential_ref ~ '^[A-Z][A-Z0-9_]{2,119}$')
);

CREATE TABLE electricity_connections (
    id                     UUID PRIMARY KEY,
    discom_id              UUID NOT NULL REFERENCES discoms (id),
    region_id              UUID REFERENCES discom_regions (id),
    organization_id        UUID NOT NULL REFERENCES organizations (id),
    site_id                UUID REFERENCES sites (id),
    consumer_number        VARCHAR(50) NOT NULL,
    connection_type_code   VARCHAR(50) NOT NULL,
    consumer_category_code VARCHAR(50) NOT NULL,
    supply_voltage_kv      NUMERIC(8, 3) NOT NULL,
    phase                  SMALLINT NOT NULL,
    sanctioned_load_kw     NUMERIC(12, 3),
    contract_demand_kva    NUMERIC(12, 3),
    status                 VARCHAR(20) NOT NULL DEFAULT 'APPLIED',
    applied_on             DATE,
    energized_on           DATE,
    created_at             TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at             TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version                BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_electricity_connection_consumer UNIQUE (discom_id, consumer_number),
    CONSTRAINT chk_electricity_connection_status CHECK (status IN ('APPLIED', 'ACTIVE', 'DISCONNECTED', 'CLOSED')),
    CONSTRAINT chk_electricity_connection_phase CHECK (phase IN (1, 3)),
    CONSTRAINT chk_electricity_connection_voltage CHECK (supply_voltage_kv > 0),
    CONSTRAINT chk_electricity_connection_load CHECK (
        (sanctioned_load_kw IS NULL OR sanctioned_load_kw > 0) AND (contract_demand_kva IS NULL OR contract_demand_kva > 0)
        AND (sanctioned_load_kw IS NOT NULL OR contract_demand_kva IS NOT NULL)),
    CONSTRAINT chk_electricity_connection_dates CHECK (energized_on IS NULL OR applied_on IS NULL OR energized_on >= applied_on)
);
CREATE INDEX idx_electricity_connections_org ON electricity_connections (organization_id);
CREATE INDEX idx_electricity_connections_site ON electricity_connections (site_id);
CREATE INDEX idx_electricity_connections_region ON electricity_connections (region_id);

CREATE TABLE utility_meters (
    id                 UUID PRIMARY KEY,
    connection_id      UUID NOT NULL REFERENCES electricity_connections (id),
    discom_id          UUID NOT NULL REFERENCES discoms (id),
    meter_number       VARCHAR(50) NOT NULL,
    meter_type_code    VARCHAR(50) NOT NULL,
    ct_ratio           VARCHAR(20),
    pt_ratio           VARCHAR(20),
    multiplying_factor NUMERIC(10, 4) NOT NULL DEFAULT 1,
    installed_on       DATE,
    removed_on         DATE,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version            BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_utility_meter_number UNIQUE (discom_id, meter_number),
    CONSTRAINT chk_utility_meter_mf CHECK (multiplying_factor > 0),
    CONSTRAINT chk_utility_meter_dates CHECK (removed_on IS NULL OR installed_on IS NULL OR removed_on >= installed_on)
);
CREATE INDEX idx_utility_meters_connection ON utility_meters (connection_id);

CREATE TABLE utility_meter_readings (
    id             UUID PRIMARY KEY,
    meter_id       UUID NOT NULL REFERENCES utility_meters (id),
    reading_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    kwh            NUMERIC(14, 3) NOT NULL,
    kvah           NUMERIC(14, 3),
    kvarh          NUMERIC(14, 3),
    max_demand_kva NUMERIC(12, 3),
    source         VARCHAR(10) NOT NULL,
    verified       BOOLEAN NOT NULL DEFAULT FALSE,
    entered_by     UUID REFERENCES users (id),
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version        BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_utility_meter_reading UNIQUE (meter_id, reading_at, source),
    CONSTRAINT chk_utility_meter_reading_source CHECK (source IN ('MANUAL', 'CSV', 'API', 'BILL')),
    CONSTRAINT chk_utility_meter_reading_values CHECK (kwh >= 0 AND (kvah IS NULL OR kvah >= 0)
        AND (kvarh IS NULL OR kvarh >= 0) AND (max_demand_kva IS NULL OR max_demand_kva >= 0))
);
CREATE INDEX idx_utility_meter_readings_meter_time ON utility_meter_readings (meter_id, reading_at);

-- Overlapping effective ranges for the same DISCOM and category are rejected by the service under a
-- row lock (an exclusion constraint would need the btree_gist extension: decision D8).
CREATE TABLE discom_tariff_profiles (
    id                  UUID PRIMARY KEY,
    discom_id           UUID NOT NULL REFERENCES discoms (id),
    category_code       VARCHAR(50) NOT NULL,
    effective_from      DATE NOT NULL,
    effective_to        DATE,
    components          TEXT NOT NULL,
    source_reference    VARCHAR(255) NOT NULL,
    approved_by_user_id UUID REFERENCES users (id),
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version             BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_discom_tariff_dates CHECK (effective_to IS NULL OR effective_to >= effective_from)
);
CREATE INDEX idx_discom_tariff_profiles_lookup ON discom_tariff_profiles (discom_id, category_code, effective_from);

CREATE TABLE discom_requests (
    id                 UUID PRIMARY KEY,
    request_number     VARCHAR(40) NOT NULL,
    discom_id          UUID NOT NULL REFERENCES discoms (id),
    region_id          UUID NOT NULL REFERENCES discom_regions (id),
    organization_id    UUID NOT NULL REFERENCES organizations (id),
    site_id            UUID REFERENCES sites (id),
    connection_id      UUID REFERENCES electricity_connections (id),
    request_type_code  VARCHAR(50) NOT NULL,
    title              VARCHAR(200) NOT NULL,
    description        VARCHAR(4000),
    requested_load_kw  NUMERIC(12, 3),
    status             VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    external_reference VARCHAR(100),
    submitted_at       TIMESTAMP WITH TIME ZONE,
    decided_at         TIMESTAMP WITH TIME ZONE,
    decided_by         UUID REFERENCES users (id),
    decision_comment   VARCHAR(2000),
    created_by         UUID NOT NULL REFERENCES users (id),
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version            BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_discom_request_number UNIQUE (request_number),
    CONSTRAINT chk_discom_request_status CHECK (status IN ('DRAFT', 'SUBMITTED', 'ACKNOWLEDGED', 'UNDER_REVIEW',
        'INFO_REQUESTED', 'APPROVED', 'REJECTED', 'CLOSED', 'CANCELLED')),
    CONSTRAINT chk_discom_request_load CHECK (requested_load_kw IS NULL OR requested_load_kw > 0)
);
CREATE INDEX idx_discom_requests_org ON discom_requests (organization_id, status);
CREATE INDEX idx_discom_requests_region ON discom_requests (region_id, status);

-- Shared, append-only status history (V3 §8.8), used first by DISCOM requests.
CREATE TABLE workflow_history (
    id            UUID PRIMARY KEY,
    entity_type   VARCHAR(40) NOT NULL,
    entity_id     UUID NOT NULL,
    from_status   VARCHAR(30),
    to_status     VARCHAR(30) NOT NULL,
    actor_user_id UUID REFERENCES users (id),
    actor_type    VARCHAR(30) NOT NULL,
    comment       VARCHAR(2000),
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version       BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_workflow_history_entity ON workflow_history (entity_type, entity_id, created_at);

CREATE OR REPLACE FUNCTION workflow_history_block_modification() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'workflow_history is append-only (% blocked)', TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_workflow_history_append_only
    BEFORE UPDATE OR DELETE ON workflow_history
    FOR EACH ROW EXECUTE FUNCTION workflow_history_block_modification();
