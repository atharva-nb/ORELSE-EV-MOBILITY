-- ============================================================================
-- V3: Add fleet_drivers table
-- ============================================================================

CREATE TABLE IF NOT EXISTS fleet_drivers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    fleet_id UUID NOT NULL REFERENCES fleets(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    driver_license_number VARCHAR(100),
    rfid_tag VARCHAR(100) UNIQUE,
    daily_charging_kwh_quota DECIMAL(8, 2) DEFAULT 100.00,
    status VARCHAR(50) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_fleet_driver_user UNIQUE (fleet_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_fleet_drivers_fleet ON fleet_drivers(fleet_id);
CREATE INDEX IF NOT EXISTS idx_fleet_drivers_user ON fleet_drivers(user_id);
CREATE INDEX IF NOT EXISTS idx_fleet_drivers_rfid ON fleet_drivers(rfid_tag);
