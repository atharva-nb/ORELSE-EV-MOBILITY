-- ============================================================================
-- V2: Seed Initial Data for ORELSE EV Mobility
-- ============================================================================

-- 1. Roles
INSERT INTO roles (id, name, description, created_at, updated_at, version)
VALUES 
    ('00000000-0000-0000-0000-000000000001', 'ROLE_SUPER_ADMIN', 'Full administrative authority across all sites, fleets, and platforms', NOW(), NOW(), 0),
    ('00000000-0000-0000-0000-000000000002', 'ROLE_FLEET_MANAGER', 'Manages corporate fleet vehicles, quotas, and driver rosters', NOW(), NOW(), 0),
    ('00000000-0000-0000-0000-000000000003', 'ROLE_OPERATOR', 'Monitors station hardware health, power loads, and active charging sessions', NOW(), NOW(), 0),
    ('00000000-0000-0000-0000-000000000004', 'ROLE_DRIVER', 'End-user vehicle driver with session start/stop and quota capabilities', NOW(), NOW(), 0);

-- 2. Users (Password is BCrypt hash for 'password123')
INSERT INTO users (id, email, password_hash, full_name, phone_number, role_id, status, created_at, updated_at, version)
VALUES 
    ('11111111-1111-1111-1111-111111111111', 'admin@orelse.com', '$2a$10$D8bJd7yNkJvB2n8p0L4MLe7uG5aA1x9vL7iY6zO4rK2tW5sF9mQ3C', 'System Super Admin', '+91 9876543210', '00000000-0000-0000-0000-000000000001', 'ACTIVE', NOW(), NOW(), 0),
    ('22222222-2222-2222-2222-222222222222', 'fleetmgr@logix.com', '$2a$10$D8bJd7yNkJvB2n8p0L4MLe7uG5aA1x9vL7iY6zO4rK2tW5sF9mQ3C', 'Logix Fleet Manager', '+91 9876543211', '00000000-0000-0000-0000-000000000002', 'ACTIVE', NOW(), NOW(), 0),
    ('33333333-3333-3333-3333-333333333333', 'operator@orelse.com', '$2a$10$D8bJd7yNkJvB2n8p0L4MLe7uG5aA1x9vL7iY6zO4rK2tW5sF9mQ3C', 'Station Lead Operator', '+91 9876543212', '00000000-0000-0000-0000-000000000003', 'ACTIVE', NOW(), NOW(), 0),
    ('44444444-4444-4444-4444-444444444444', 'driver@logix.com', '$2a$10$D8bJd7yNkJvB2n8p0L4MLe7uG5aA1x9vL7iY6zO4rK2tW5sF9mQ3C', 'Rajesh Sharma', '+91 9876543213', '00000000-0000-0000-0000-000000000004', 'ACTIVE', NOW(), NOW(), 0);

-- 3. Sites
INSERT INTO sites (id, site_code, name, address, city, state, postal_code, latitude, longitude, total_grid_capacity_kw, status, created_at, updated_at, version)
VALUES 
    ('10000000-0000-0000-0000-000000000001', 'SITE-BLR-01', 'Electronic City EV Mobility Campus', 'Plot 42, Phase 1, Electronic City', 'Bengaluru', 'Karnataka', '560100', 12.8452145, 77.6601684, 500.00, 'ACTIVE', NOW(), NOW(), 0);

-- 4. Stations (One site can contain multiple stations)
INSERT INTO stations (id, site_id, station_code, name, zone_location, station_type, status, created_at, updated_at, version)
VALUES 
    ('15000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'STN-BLR-01-A', 'East Canopy Fast Charging Hub', 'Bay A - East Canopy', 'COMMERCIAL_FAST_CHARGING', 'ACTIVE', NOW(), NOW(), 0),
    ('15000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001', 'STN-BLR-01-B', 'West Logistics Fleet Depot', 'Bay B - Ground Fleet Yard', 'DEPOT_OVERNIGHT', 'ACTIVE', NOW(), NOW(), 0);

-- 5. Chargers (One station can contain multiple chargers)
INSERT INTO chargers (id, station_id, cms_charger_id, serial_number, vendor, model, firmware_version, max_power_output_kw, power_type, connectivity_status, last_heartbeat_at, created_at, updated_at, version)
VALUES 
    ('20000000-0000-0000-0000-000000000001', '15000000-0000-0000-0000-000000000001', 'CP-BLR-101', 'ABB-TERRA-2026-001', 'ABB', 'Terra 124', 'v3.2.1-prod', 120.00, 'DC', 'ONLINE', NOW(), NOW(), NOW(), 0),
    ('20000000-0000-0000-0000-000000000002', '15000000-0000-0000-0000-000000000002', 'CP-BLR-102', 'SCH-EVLINK-2026-002', 'Schneider', 'EVlink Pro AC', 'v2.1.0', 44.00, 'AC', 'ONLINE', NOW(), NOW(), NOW(), 0);

-- 6. Tariff References
INSERT INTO tariff_references (id, tariff_code, name, currency, energy_rate_per_kwh, idle_fee_per_minute, grace_period_mins, is_active, created_at, updated_at, version)
VALUES 
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', 'TRF-DC-COMMERCIAL-01', 'Commercial DC Fast Charging Tariff', 'INR', 21.50, 2.00, 15, TRUE, NOW(), NOW(), 0),
    ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', 'TRF-AC-STANDARD-01', 'Standard AC Commercial Tariff', 'INR', 14.00, 1.00, 20, TRUE, NOW(), NOW(), 0);

-- 7. Connectors (One charger can contain multiple connectors)
INSERT INTO connectors (id, charger_id, connector_index, type, max_power_kw, current_status, tariff_reference_id, created_at, updated_at, version)
VALUES 
    ('30000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001', 1, 'CCS2', 60.00, 'AVAILABLE', 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', NOW(), NOW(), 0),
    ('30000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000001', 2, 'CCS2', 60.00, 'AVAILABLE', 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', NOW(), NOW(), 0),
    ('30000000-0000-0000-0000-000000000003', '20000000-0000-0000-0000-000000000002', 1, 'TYPE_2', 22.00, 'AVAILABLE', 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', NOW(), NOW(), 0),
    ('30000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000002', 2, 'TYPE_2', 22.00, 'AVAILABLE', 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', NOW(), NOW(), 0);

-- 8. Fleets
INSERT INTO fleets (id, fleet_code, company_name, tax_registration_no, billing_model, credit_limit, current_balance, manager_user_id, status, created_at, updated_at, version)
VALUES 
    ('40000000-0000-0000-0000-000000000001', 'FLT-LOGIX-01', 'Logix Green Express Logistics Pvt Ltd', '29ABCDE1234F1Z5', 'POSTPAID_MONTHLY', 150000.00, 32400.00, '22222222-2222-2222-2222-222222222222', 'ACTIVE', NOW(), NOW(), 0);

-- 9. Vehicles
INSERT INTO vehicles (id, license_plate, vin, make, model, battery_capacity_kwh, supported_connectors, rfid_tag, status, created_at, updated_at, version)
VALUES 
    ('50000000-0000-0000-0000-000000000001', 'KA01EV2026', 'MAT84729104829101', 'Tata Motors', 'Ace EV Cargo', 21.30, 'CCS2,TYPE_2', 'RFID-TAG-VEH-001', 'ACTIVE', NOW(), NOW(), 0),
    ('50000000-0000-0000-0000-000000000002', 'KA01EV2027', 'MAT84729104829102', 'Tata Motors', 'Nexon EV Commercial', 40.50, 'CCS2', 'RFID-TAG-VEH-002', 'ACTIVE', NOW(), NOW(), 0);

-- 10. Fleet Vehicles (Vehicles may belong to fleets)
INSERT INTO fleet_vehicles (id, fleet_id, vehicle_id, assigned_at, is_active, daily_charging_kwh_quota, notes, created_at, updated_at, version)
VALUES 
    ('55000000-0000-0000-0000-000000000001', '40000000-0000-0000-0000-000000000001', '50000000-0000-0000-0000-000000000001', NOW(), TRUE, 80.00, 'Primary delivery cargo van', NOW(), NOW(), 0),
    ('55000000-0000-0000-0000-000000000002', '40000000-0000-0000-0000-000000000001', '50000000-0000-0000-0000-000000000002', NOW(), TRUE, 120.00, 'Regional supervisor EV', NOW(), NOW(), 0);

-- 11. Charging Sessions (With unique CMS session reference)
INSERT INTO charging_sessions (id, session_code, charger_id, connector_id, cms_session_reference, user_id, vehicle_id, fleet_id, auth_method, status, start_time, stop_time, start_meter_kwh, stop_meter_kwh, total_energy_kwh, peak_power_kw, initial_soc_percent, final_soc_percent, stop_reason, created_at, updated_at, version)
VALUES 
    ('60000000-0000-0000-0000-000000000001', 'SES-20261124-0001', '20000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000001', 'CMS-SES-20261124-001', '44444444-4444-4444-4444-444444444444', '50000000-0000-0000-0000-000000000001', '40000000-0000-0000-0000-000000000001', 'RFID', 'COMPLETED', NOW() - INTERVAL '2 hours', NOW() - INTERVAL '1 hour', 1042.500, 1061.200, 18.700, 58.40, 22.00, 95.00, 'VEHICLE_FULL', NOW() - INTERVAL '2 hours', NOW() - INTERVAL '1 hour', 0);

-- 12. Meter Readings
INSERT INTO meter_readings (session_id, charger_id, connector_id, recorded_at, energy_meter_kwh, active_power_kw, current_amperage, voltage, soc_percent)
VALUES 
    ('60000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000001', NOW() - INTERVAL '110 minutes', 1048.200, 58.40, 146.00, 400.00, 45.00),
    ('60000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000001', NOW() - INTERVAL '65 minutes', 1061.200, 12.50, 31.25, 400.00, 95.00);

-- 13. Finance Sync (Maintains external transaction/invoice refs without duplicating existing Finance billing data)
INSERT INTO finance_syncs (id, session_id, finance_transaction_ref, finance_invoice_ref, sync_status, total_amount_billed, currency, idempotency_key, sync_attempts, last_synced_at, created_at, updated_at, version)
VALUES 
    ('70000000-0000-0000-0000-000000000001', '60000000-0000-0000-0000-000000000001', 'TXN-FIN-20261124-991', 'INV-FIN-20261124-884', 'SYNCED', 474.42, 'INR', 'IDEMP-60000000-0000-0000-0000-000000000001', 1, NOW() - INTERVAL '55 minutes', NOW() - INTERVAL '58 minutes', NOW() - INTERVAL '55 minutes', 0);

-- 14. Integration Outbox (Events awaiting delivery to Finance)
INSERT INTO integration_outbox (id, aggregate_type, aggregate_id, event_type, payload, destination, status, retry_count, max_retries, next_retry_at, created_at, processed_at)
VALUES 
    ('80000000-0000-0000-0000-000000000001', 'CHARGING_SESSION', '60000000-0000-0000-0000-000000000001', 'SESSION_BILLED', '{"sessionCode":"SES-20261124-0001","amount":474.42,"currency":"INR"}', 'SOUTHBOUND_FINANCE', 'PUBLISHED', 0, 5, NOW(), NOW() - INTERVAL '58 minutes', NOW() - INTERVAL '55 minutes');

-- 15. Integration Error (Failed integration attempts recording)
INSERT INTO integration_errors (id, target_system, operation_name, reference_id, error_code, error_message, stack_trace, request_payload, response_payload, occurred_at, resolved, resolved_at, resolution_notes)
VALUES 
    ('90000000-0000-0000-0000-000000000001', 'CMS', 'RemoteStartTransaction', 'CP-BLR-101', 'TIMEOUT', 'Socket read timeout from CMS gateway', 'java.net.SocketTimeoutException: Read timed out', '{"chargerId":"CP-BLR-101","connectorIndex":1}', '{"error":"Gateway Timeout"}', NOW() - INTERVAL '3 hours', TRUE, NOW() - INTERVAL '2 hours', 'Auto-resolved after retry connection re-established');
