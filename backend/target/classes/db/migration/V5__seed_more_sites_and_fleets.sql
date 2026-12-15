-- ============================================================================
-- V5: Seed Additional Sites, Fleets, Chargers and Vehicles for Complete UI Data
-- ============================================================================

-- Sites
INSERT INTO sites (id, site_code, name, address, city, state, postal_code, latitude, longitude, total_grid_capacity_kw, status, created_at, updated_at, version)
VALUES
    ('10000000-0000-0000-0000-000000000002', 'SITE-MUM-01', 'Bandra-Kurla Complex Hub', 'G Block, BKC, Bandra East', 'Mumbai', 'Maharashtra', '400051', 19.065714, 72.868221, 750.00, 'ACTIVE', NOW(), NOW(), 0),
    ('10000000-0000-0000-0000-000000000003', 'SITE-DEL-01', 'Aerocity Supercharger Park', 'Asset Area 4, Hospitality District, Aerocity', 'New Delhi', 'Delhi', '110037', 28.550241, 77.119312, 1000.00, 'ACTIVE', NOW(), NOW(), 0),
    ('10000000-0000-0000-0000-000000000004', 'SITE-HYD-01', 'HITEC City Logistics Yard', 'Survey 64, Madhapur', 'Hyderabad', 'Telangana', '500081', 17.448291, 78.391482, 600.00, 'ACTIVE', NOW(), NOW(), 0)
ON CONFLICT (id) DO NOTHING;

-- Stations
INSERT INTO stations (id, site_id, station_code, name, zone_location, station_type, status, created_at, updated_at, version)
VALUES
    ('15000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000002', 'STN-MUM-01-A', 'BKC Ultra-Fast Wing', 'Bay A - Ground Floor', 'COMMERCIAL_FAST_CHARGING', 'ACTIVE', NOW(), NOW(), 0),
    ('15000000-0000-0000-0000-000000000004', '10000000-0000-0000-0000-000000000003', 'STN-DEL-01-A', 'Aerocity Main Bay', 'Bay A - Entrance', 'COMMERCIAL_FAST_CHARGING', 'ACTIVE', NOW(), NOW(), 0),
    ('15000000-0000-0000-0000-000000000005', '10000000-0000-0000-0000-000000000004', 'STN-HYD-01-A', 'HITEC Logistics Depot', 'Bay 1 - Main Yard', 'DEPOT_OVERNIGHT', 'ACTIVE', NOW(), NOW(), 0)
ON CONFLICT (id) DO NOTHING;

-- Chargers
INSERT INTO chargers (id, station_id, cms_charger_id, serial_number, vendor, model, firmware_version, max_power_output_kw, power_type, connectivity_status, last_heartbeat_at, created_at, updated_at, version)
VALUES
    ('20000000-0000-0000-0000-000000000003', '15000000-0000-0000-0000-000000000003', 'CP-MUM-201', 'KEM-HIGH-2026-081', 'Kempower', 'Satellite C800', 'v4.1.0', 200.00, 'DC', 'ONLINE', NOW(), NOW(), NOW(), 0),
    ('20000000-0000-0000-0000-000000000004', '15000000-0000-0000-0000-000000000004', 'CP-DEL-301', 'TRT-RT-2026-092', 'Tritium', 'RTM75', 'v2.8.2', 75.00, 'DC', 'ONLINE', NOW(), NOW(), NOW(), 0),
    ('20000000-0000-0000-0000-000000000005', '15000000-0000-0000-0000-000000000005', 'CP-HYD-401', 'ABB-TERRA-2026-055', 'ABB', 'Terra 184', 'v3.4.0', 180.00, 'DC', 'ONLINE', NOW(), NOW(), NOW(), 0)
ON CONFLICT (id) DO NOTHING;

-- Connectors
INSERT INTO connectors (id, charger_id, connector_index, type, max_power_kw, current_status, tariff_reference_id, created_at, updated_at, version)
VALUES
    ('30000000-0000-0000-0000-000000000005', '20000000-0000-0000-0000-000000000003', 1, 'CCS2', 150.00, 'AVAILABLE', 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', NOW(), NOW(), 0),
    ('30000000-0000-0000-0000-000000000006', '20000000-0000-0000-0000-000000000004', 1, 'CCS2', 75.00, 'AVAILABLE', 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', NOW(), NOW(), 0),
    ('30000000-0000-0000-0000-000000000007', '20000000-0000-0000-0000-000000000005', 1, 'CCS2', 90.00, 'AVAILABLE', 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', NOW(), NOW(), 0)
ON CONFLICT (id) DO NOTHING;

-- Fleets
INSERT INTO fleets (id, fleet_code, company_name, tax_registration_no, billing_model, credit_limit, current_balance, manager_user_id, status, created_at, updated_at, version)
VALUES
    ('40000000-0000-0000-0000-000000000002', 'FLT-QKFAST-02', 'QuickFast Last-Mile Deliveries', '27ABCDE5678F1Z2', 'PREPAID', 50000.00, 14200.00, '22222222-2222-2222-2222-222222222222', 'ACTIVE', NOW(), NOW(), 0),
    ('40000000-0000-0000-0000-000000000003', 'FLT-METRO-03', 'Metro Cabs Electric Shuttle Fleet', '07ABCDE9012F1Z8', 'POSTPAID_MONTHLY', 200000.00, 78500.00, '22222222-2222-2222-2222-222222222222', 'ACTIVE', NOW(), NOW(), 0),
    ('40000000-0000-0000-0000-000000000004', 'FLT-BLUEDART-04', 'BlueDart Urban Express Logistics', '36ABCDE3456F1Z9', 'POSTPAID_MONTHLY', 300000.00, 45000.00, '22222222-2222-2222-2222-222222222222', 'ACTIVE', NOW(), NOW(), 0)
ON CONFLICT (id) DO NOTHING;

-- Vehicles
INSERT INTO vehicles (id, license_plate, vin, make, model, battery_capacity_kwh, supported_connectors, rfid_tag, status, created_at, updated_at, version)
VALUES
    ('50000000-0000-0000-0000-000000000003', 'MH02EV8811', 'BYD10472910488121', 'BYD', 'Atto 3 Cargo', 60.48, 'CCS2', 'RFID-TAG-VEH-003', 'ACTIVE', NOW(), NOW(), 0),
    ('50000000-0000-0000-0000-000000000004', 'DL01EV4499', 'MG482910482910456', 'MG Motor', 'ZS EV Fleet', 50.30, 'CCS2,TYPE_2', 'RFID-TAG-VEH-004', 'ACTIVE', NOW(), NOW(), 0)
ON CONFLICT (id) DO NOTHING;

-- Fleet Vehicles
INSERT INTO fleet_vehicles (id, fleet_id, vehicle_id, assigned_at, is_active, daily_charging_kwh_quota, notes, created_at, updated_at, version)
VALUES
    ('55000000-0000-0000-0000-000000000003', '40000000-0000-0000-0000-000000000002', '50000000-0000-0000-0000-000000000003', NOW(), TRUE, 100.00, 'QuickFast cargo delivery', NOW(), NOW(), 0),
    ('55000000-0000-0000-0000-000000000004', '40000000-0000-0000-0000-000000000003', '50000000-0000-0000-0000-000000000004', NOW(), TRUE, 150.00, 'Metro Cabs airport transfer', NOW(), NOW(), 0)
ON CONFLICT (id) DO NOTHING;
