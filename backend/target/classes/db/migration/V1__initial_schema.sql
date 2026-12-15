-- ============================================================================
-- V1: Initial Database Schema for ORELSE EV Mobility (15 Core Domain Entities)
-- ============================================================================

-- 1. Roles
CREATE TABLE roles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(50) NOT NULL UNIQUE,
    description VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_roles_name ON roles(name);

-- 2. Users
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    phone_number VARCHAR(25),
    role_id UUID NOT NULL REFERENCES roles(id) ON DELETE RESTRICT,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_role_id ON users(role_id);
CREATE INDEX idx_users_status ON users(status);

-- 3. Sites (Premises / Geographical Real Estate)
CREATE TABLE sites (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    site_code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(200) NOT NULL,
    address TEXT NOT NULL,
    city VARCHAR(100) NOT NULL,
    state VARCHAR(100) NOT NULL,
    postal_code VARCHAR(20) NOT NULL,
    latitude DECIMAL(10, 7) NOT NULL,
    longitude DECIMAL(10, 7) NOT NULL,
    total_grid_capacity_kw DECIMAL(8, 2) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_sites_code ON sites(site_code);
CREATE INDEX idx_sites_city ON sites(city);
CREATE INDEX idx_sites_status ON sites(status);

-- 4. Stations (One site can contain multiple stations)
CREATE TABLE stations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    site_id UUID NOT NULL REFERENCES sites(id) ON DELETE RESTRICT,
    station_code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    zone_location VARCHAR(100),
    station_type VARCHAR(50) NOT NULL DEFAULT 'COMMERCIAL_FAST_CHARGING',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_stations_site ON stations(site_id);
CREATE INDEX idx_stations_code ON stations(station_code);
CREATE INDEX idx_stations_status ON stations(status);

-- 5. Chargers (One station can contain multiple chargers)
CREATE TABLE chargers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    station_id UUID NOT NULL REFERENCES stations(id) ON DELETE RESTRICT,
    cms_charger_id VARCHAR(100) NOT NULL UNIQUE,
    serial_number VARCHAR(100),
    vendor VARCHAR(100),
    model VARCHAR(100),
    firmware_version VARCHAR(50),
    max_power_output_kw DECIMAL(8, 2) NOT NULL,
    power_type VARCHAR(10) NOT NULL,
    connectivity_status VARCHAR(20) NOT NULL DEFAULT 'OFFLINE',
    last_heartbeat_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_chargers_station ON chargers(station_id);
CREATE INDEX idx_chargers_cms_id ON chargers(cms_charger_id);
CREATE INDEX idx_chargers_status ON chargers(connectivity_status);

-- 6. Tariff References
CREATE TABLE tariff_references (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tariff_code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    energy_rate_per_kwh DECIMAL(10, 2) NOT NULL,
    idle_fee_per_minute DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    grace_period_mins INT NOT NULL DEFAULT 15,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_tariff_code ON tariff_references(tariff_code);

-- 7. Connectors (One charger can contain multiple connectors)
CREATE TABLE connectors (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    charger_id UUID NOT NULL REFERENCES chargers(id) ON DELETE CASCADE,
    connector_index INT NOT NULL,
    type VARCHAR(50) NOT NULL,
    max_power_kw DECIMAL(8, 2) NOT NULL,
    current_status VARCHAR(30) NOT NULL DEFAULT 'AVAILABLE',
    tariff_reference_id UUID REFERENCES tariff_references(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_charger_connector UNIQUE (charger_id, connector_index)
);

CREATE INDEX idx_connectors_charger ON connectors(charger_id);
CREATE INDEX idx_connectors_status ON connectors(current_status);

-- 8. Fleets
CREATE TABLE fleets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    fleet_code VARCHAR(50) NOT NULL UNIQUE,
    company_name VARCHAR(200) NOT NULL,
    tax_registration_no VARCHAR(50),
    billing_model VARCHAR(20) NOT NULL,
    credit_limit DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    current_balance DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    manager_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_fleets_code ON fleets(fleet_code);
CREATE INDEX idx_fleets_status ON fleets(status);

-- 9. Vehicles
CREATE TABLE vehicles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    license_plate VARCHAR(50) NOT NULL UNIQUE,
    vin VARCHAR(50) NOT NULL UNIQUE,
    make VARCHAR(100) NOT NULL,
    model VARCHAR(100) NOT NULL,
    battery_capacity_kwh DECIMAL(6, 2) NOT NULL,
    supported_connectors VARCHAR(100) NOT NULL,
    rfid_tag VARCHAR(100) UNIQUE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_vehicles_license ON vehicles(license_plate);
CREATE INDEX idx_vehicles_vin ON vehicles(vin);
CREATE INDEX idx_vehicles_rfid ON vehicles(rfid_tag);

-- 10. Fleet Vehicles (Vehicles may belong to fleets)
CREATE TABLE fleet_vehicles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    fleet_id UUID NOT NULL REFERENCES fleets(id) ON DELETE CASCADE,
    vehicle_id UUID NOT NULL REFERENCES vehicles(id) ON DELETE CASCADE,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    unassigned_at TIMESTAMPTZ,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    daily_charging_kwh_quota DECIMAL(8, 2) DEFAULT 120.00,
    notes VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_fleet_vehicle_active UNIQUE (vehicle_id, is_active)
);

CREATE INDEX idx_fleet_vehicles_fleet ON fleet_vehicles(fleet_id);
CREATE INDEX idx_fleet_vehicles_vehicle ON fleet_vehicles(vehicle_id);

-- 11. Charging Sessions (Referencing relevant charger and connector with unique external CMS session reference)
CREATE TABLE charging_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_code VARCHAR(50) NOT NULL UNIQUE,
    charger_id UUID NOT NULL REFERENCES chargers(id) ON DELETE RESTRICT,
    connector_id UUID NOT NULL REFERENCES connectors(id) ON DELETE RESTRICT,
    cms_session_reference VARCHAR(100) UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    vehicle_id UUID REFERENCES vehicles(id) ON DELETE SET NULL,
    fleet_id UUID REFERENCES fleets(id) ON DELETE SET NULL,
    auth_method VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL,
    start_time TIMESTAMPTZ,
    stop_time TIMESTAMPTZ,
    start_meter_kwh DECIMAL(12, 3),
    stop_meter_kwh DECIMAL(12, 3),
    total_energy_kwh DECIMAL(12, 3) NOT NULL DEFAULT 0.000,
    peak_power_kw DECIMAL(8, 2) NOT NULL DEFAULT 0.00,
    initial_soc_percent DECIMAL(5, 2),
    final_soc_percent DECIMAL(5, 2),
    stop_reason VARCHAR(50),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_sessions_code ON charging_sessions(session_code);
CREATE INDEX idx_sessions_charger ON charging_sessions(charger_id);
CREATE INDEX idx_sessions_connector ON charging_sessions(connector_id);
CREATE INDEX idx_sessions_cms_ref ON charging_sessions(cms_session_reference);
CREATE INDEX idx_sessions_user ON charging_sessions(user_id);
CREATE INDEX idx_sessions_fleet ON charging_sessions(fleet_id);
CREATE INDEX idx_sessions_status ON charging_sessions(status);
CREATE INDEX idx_sessions_created ON charging_sessions(created_at DESC);

-- 12. Meter Readings
CREATE TABLE meter_readings (
    id BIGSERIAL PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES charging_sessions(id) ON DELETE CASCADE,
    charger_id UUID NOT NULL REFERENCES chargers(id) ON DELETE RESTRICT,
    connector_id UUID NOT NULL REFERENCES connectors(id) ON DELETE RESTRICT,
    recorded_at TIMESTAMPTZ NOT NULL,
    energy_meter_kwh DECIMAL(12, 3) NOT NULL,
    active_power_kw DECIMAL(8, 2) NOT NULL,
    current_amperage DECIMAL(8, 2),
    voltage DECIMAL(8, 2),
    soc_percent DECIMAL(5, 2)
);

CREATE INDEX idx_meter_readings_session_time ON meter_readings(session_id, recorded_at DESC);
CREATE INDEX idx_meter_readings_connector_time ON meter_readings(connector_id, recorded_at DESC);

-- 13. Finance Sync (Maintains Finance transaction/invoice references and sync status without duplicate billing data)
CREATE TABLE finance_syncs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL UNIQUE REFERENCES charging_sessions(id) ON DELETE RESTRICT,
    finance_transaction_ref VARCHAR(100) UNIQUE,
    finance_invoice_ref VARCHAR(100) UNIQUE,
    sync_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    total_amount_billed DECIMAL(10, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    sync_attempts INT NOT NULL DEFAULT 0,
    last_synced_at TIMESTAMPTZ,
    last_error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_finance_sync_status ON finance_syncs(sync_status);
CREATE INDEX idx_finance_sync_invoice_ref ON finance_syncs(finance_invoice_ref);
CREATE INDEX idx_finance_sync_txn_ref ON finance_syncs(finance_transaction_ref);
CREATE INDEX idx_finance_sync_idempotency ON finance_syncs(idempotency_key);

-- 14. Integration Outbox (Stores events awaiting delivery to Finance)
CREATE TABLE integration_outbox (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    aggregate_type VARCHAR(50) NOT NULL,
    aggregate_id VARCHAR(100) NOT NULL,
    event_type VARCHAR(50) NOT NULL,
    payload TEXT NOT NULL,
    destination VARCHAR(50) NOT NULL DEFAULT 'SOUTHBOUND_FINANCE',
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    retry_count INT NOT NULL DEFAULT 0,
    max_retries INT NOT NULL DEFAULT 5,
    next_retry_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    processed_at TIMESTAMPTZ
);

CREATE INDEX idx_outbox_status_next_retry ON integration_outbox(status, next_retry_at);
CREATE INDEX idx_outbox_aggregate ON integration_outbox(aggregate_type, aggregate_id);

-- 15. Integration Error (Records failed integration attempts)
CREATE TABLE integration_errors (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    target_system VARCHAR(50) NOT NULL,
    operation_name VARCHAR(100) NOT NULL,
    reference_id VARCHAR(100),
    error_code VARCHAR(50),
    error_message TEXT NOT NULL,
    stack_trace TEXT,
    request_payload TEXT,
    response_payload TEXT,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved BOOLEAN NOT NULL DEFAULT FALSE,
    resolved_at TIMESTAMPTZ,
    resolution_notes TEXT
);

CREATE INDEX idx_integration_errors_system ON integration_errors(target_system);
CREATE INDEX idx_integration_errors_resolved ON integration_errors(resolved);
CREATE INDEX idx_integration_errors_occurred ON integration_errors(occurred_at DESC);
