-- ============================================================================
-- V8: Seed Enterprise RBAC Organizations, Roles, Permissions, Mappings & Users
-- ============================================================================

-- 1. Seed Organizations
INSERT INTO organizations (id, org_code, name, description, status, created_at, updated_at, version)
VALUES
    ('a0000000-0000-0000-0000-000000000001', 'ORG-ORELSE-HQ', 'ORELSE Mobility HQ', 'Primary national EV charging network and fleet operations', 'ACTIVE', NOW(), NOW(), 0),
    ('a0000000-0000-0000-0000-000000000002', 'ORG-METRO-CORP', 'Metro E-Mobility Partner Corp', 'Regional corporate partner organization for tenant isolation', 'ACTIVE', NOW(), NOW(), 0)
ON CONFLICT (org_code) DO NOTHING;

-- Backfill existing sites & fleets into primary organization if unassigned
UPDATE sites SET organization_id = 'a0000000-0000-0000-0000-000000000001' WHERE organization_id IS NULL;
UPDATE fleets SET organization_id = 'a0000000-0000-0000-0000-000000000001' WHERE organization_id IS NULL;

-- Seed a sample hub and fleet in second organization for cross-org verification
INSERT INTO sites (id, organization_id, site_code, name, address, city, state, postal_code, latitude, longitude, total_grid_capacity_kw, status, created_at, updated_at, version)
VALUES
    ('10000000-0000-0000-0000-000000000099', 'a0000000-0000-0000-0000-000000000002', 'SITE-MTR-01', 'Metro Partner Depot West', 'Plot 12, Western Express Highway', 'Mumbai', 'Maharashtra', '400063', 19.1568000, 72.8549000, 400.00, 'ACTIVE', NOW(), NOW(), 0)
ON CONFLICT (site_code) DO NOTHING;

-- 2. Normalize existing legacy role names and ensure all 7 enterprise roles exist
UPDATE roles SET name = 'SUPER_ADMIN' WHERE name = 'ROLE_SUPER_ADMIN' AND NOT EXISTS (SELECT 1 FROM roles WHERE name = 'SUPER_ADMIN');
UPDATE roles SET name = 'FLEET_MANAGER' WHERE name = 'ROLE_FLEET_MANAGER' AND NOT EXISTS (SELECT 1 FROM roles WHERE name = 'FLEET_MANAGER');
UPDATE roles SET name = 'EV_OPERATOR' WHERE name = 'ROLE_OPERATOR' AND NOT EXISTS (SELECT 1 FROM roles WHERE name = 'EV_OPERATOR');
UPDATE roles SET name = 'DRIVER' WHERE name = 'ROLE_DRIVER' AND NOT EXISTS (SELECT 1 FROM roles WHERE name = 'DRIVER');

INSERT INTO roles (id, name, description, created_at, updated_at, version)
VALUES
    ('00000000-0000-0000-0000-000000000001', 'SUPER_ADMIN', 'Full platform administrative authority across all organizations and systems', NOW(), NOW(), 0),
    ('00000000-0000-0000-0000-000000000002', 'FLEET_MANAGER', 'Manages assigned corporate fleets, vehicles, drivers, and charging utilization', NOW(), NOW(), 0),
    ('00000000-0000-0000-0000-000000000003', 'EV_OPERATOR', 'Monitors charging infrastructure and executes live charger/session operations', NOW(), NOW(), 0),
    ('00000000-0000-0000-0000-000000000004', 'DRIVER', 'End-user vehicle driver with basic session capabilities', NOW(), NOW(), 0),
    ('00000000-0000-0000-0000-000000000005', 'ORGANIZATION_ADMIN', 'Manages users, sites, fleets, chargers, and operations within their organization', NOW(), NOW(), 0),
    ('00000000-0000-0000-0000-000000000006', 'SITE_MANAGER', 'Manages chargers, sessions, energy telemetry, and configurations for assigned sites', NOW(), NOW(), 0),
    ('00000000-0000-0000-0000-000000000007', 'FINANCE_VIEWER', 'Read-only access to finance sync records, billing statuses, and financial reports', NOW(), NOW(), 0),
    ('00000000-0000-0000-0000-000000000008', 'AUDITOR', 'Read-only access to audit trails, compliance reports, and operational telemetry', NOW(), NOW(), 0)
ON CONFLICT (name) DO NOTHING;

-- 3. Seed Granular Permissions across all 11 platform modules
INSERT INTO permissions (id, name, module, description, created_at, updated_at, version)
VALUES
    ('b0000000-0000-0000-0000-000000000001', 'DASHBOARD_VIEW', 'DASHBOARD', 'View operational dashboard and telemetry summaries', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000010', 'SITE_VIEW', 'SITES', 'View charging sites and grid capacity metrics', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000011', 'SITE_CREATE', 'SITES', 'Create new charging sites', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000012', 'SITE_UPDATE', 'SITES', 'Edit site metadata and electrical capacity limits', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000013', 'SITE_DELETE', 'SITES', 'Decommission charging sites', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000020', 'CHARGER_VIEW', 'CHARGERS', 'View EV chargers, connectors, and live hardware telemetry', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000021', 'CHARGER_CREATE', 'CHARGERS', 'Register new EV chargers and connectors', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000022', 'CHARGER_UPDATE', 'CHARGERS', 'Update charger configuration and firmware attributes', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000023', 'CHARGER_STATUS_UPDATE', 'CHARGERS', 'Change connector operational status', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000024', 'TARIFF_VIEW', 'CHARGERS', 'View tariff plans', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000025', 'TARIFF_MANAGE', 'CHARGERS', 'Create and configure pricing tariff plans', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000030', 'SESSION_VIEW', 'SESSIONS', 'View charging sessions and live session energy metrics', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000031', 'SESSION_START', 'SESSIONS', 'Initiate remote charging sessions', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000032', 'SESSION_STOP', 'SESSIONS', 'Stop active charging sessions', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000033', 'SESSION_UNLOCK', 'SESSIONS', 'Dispatch emergency connector unlock commands', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000040', 'VEHICLE_VIEW', 'VEHICLES', 'View EV fleet vehicles and RFID assignments', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000041', 'VEHICLE_CREATE', 'VEHICLES', 'Register new electric vehicles', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000042', 'VEHICLE_UPDATE', 'VEHICLES', 'Update vehicle metadata and fleet mapping', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000050', 'FLEET_VIEW', 'FLEETS', 'View fleet accounts and utilization statistics', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000051', 'FLEET_CREATE', 'FLEETS', 'Onboard new B2B fleet accounts', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000052', 'FLEET_UPDATE', 'FLEETS', 'Update fleet settings, credit limits, and billing status', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000053', 'FLEET_ASSIGN', 'FLEETS', 'Assign or remove vehicles and drivers from fleets', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000060', 'ENERGY_VIEW', 'ENERGY_REPORTS', 'View electrical grid overview, site loads, and meter telemetry', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000061', 'METER_READING_INGEST', 'ENERGY_REPORTS', 'Ingest telemetry meter reading packets', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000062', 'REPORT_VIEW', 'ENERGY_REPORTS', 'Generate and view energy, fleet, and financial reports', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000063', 'REPORT_EXPORT', 'ENERGY_REPORTS', 'Export analytical audit reports', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000070', 'FINANCE_VIEW', 'FINANCE', 'View invoice sync statuses, billing records, and outbox queue', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000071', 'FINANCE_SYNC_TRIGGER', 'FINANCE', 'Trigger outbox synchronization with Southbound Finance', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000072', 'FINANCE_REFUND', 'FINANCE', 'Initiate customer billing refunds', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000080', 'USER_VIEW', 'USERS', 'View platform user accounts and access profiles', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000081', 'USER_CREATE', 'USERS', 'Create new platform user accounts', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000082', 'USER_UPDATE', 'USERS', 'Edit existing user details and organization assignments', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000083', 'USER_STATUS_UPDATE', 'USERS', 'Activate or deactivate user accounts', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000084', 'USER_ACCESS_ASSIGN', 'USERS', 'Assign roles, sites, and fleets to users', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000090', 'ROLE_VIEW', 'ROLES', 'View RBAC roles and permission matrices', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000091', 'ROLE_MANAGE', 'ROLES', 'Modify role-to-permission assignments', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000100', 'AUDIT_LOG_VIEW', 'AUDIT_LOGS', 'View immutable security and operational audit logs', NOW(), NOW(), 0)
ON CONFLICT (name) DO NOTHING;

-- 4. Map Permissions to Roles via role_permissions

-- SUPER_ADMIN: ALL permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p WHERE r.name = 'SUPER_ADMIN'
ON CONFLICT DO NOTHING;

-- ORGANIZATION_ADMIN: All permissions within own organization except global ROLE_MANAGE
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name <> 'ROLE_MANAGE' WHERE r.name = 'ORGANIZATION_ADMIN'
ON CONFLICT DO NOTHING;

-- SITE_MANAGER: Assigned sites, chargers, sessions, telemetry, reports
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'DASHBOARD_VIEW', 'SITE_VIEW', 'SITE_UPDATE',
    'CHARGER_VIEW', 'CHARGER_CREATE', 'CHARGER_UPDATE', 'CHARGER_STATUS_UPDATE', 'TARIFF_VIEW',
    'SESSION_VIEW', 'SESSION_START', 'SESSION_STOP', 'SESSION_UNLOCK',
    'ENERGY_VIEW', 'METER_READING_INGEST', 'REPORT_VIEW', 'REPORT_EXPORT'
) WHERE r.name = 'SITE_MANAGER'
ON CONFLICT DO NOTHING;

-- EV_OPERATOR: Operational actions across chargers & live sessions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'DASHBOARD_VIEW', 'SITE_VIEW',
    'CHARGER_VIEW', 'CHARGER_STATUS_UPDATE', 'TARIFF_VIEW',
    'SESSION_VIEW', 'SESSION_START', 'SESSION_STOP', 'SESSION_UNLOCK',
    'ENERGY_VIEW', 'METER_READING_INGEST', 'REPORT_VIEW'
) WHERE r.name = 'EV_OPERATOR'
ON CONFLICT DO NOTHING;

-- FLEET_MANAGER: Assigned fleets, vehicles, sessions, and utilization reports
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'DASHBOARD_VIEW', 'SITE_VIEW', 'CHARGER_VIEW', 'TARIFF_VIEW',
    'SESSION_VIEW', 'SESSION_START', 'SESSION_STOP',
    'VEHICLE_VIEW', 'VEHICLE_CREATE', 'VEHICLE_UPDATE',
    'FLEET_VIEW', 'FLEET_UPDATE', 'FLEET_ASSIGN',
    'ENERGY_VIEW', 'REPORT_VIEW', 'REPORT_EXPORT'
) WHERE r.name = 'FLEET_MANAGER'
ON CONFLICT DO NOTHING;

-- FINANCE_VIEWER: Strictly read-only finance status, dashboard, and financial reports
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'DASHBOARD_VIEW', 'FINANCE_VIEW', 'REPORT_VIEW', 'REPORT_EXPORT'
) WHERE r.name = 'FINANCE_VIEWER'
ON CONFLICT DO NOTHING;

-- AUDITOR: Strictly read-only across audit logs, reports, operational entities, and IAM visibility
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'DASHBOARD_VIEW', 'SITE_VIEW', 'CHARGER_VIEW', 'TARIFF_VIEW',
    'SESSION_VIEW', 'VEHICLE_VIEW', 'FLEET_VIEW', 'ENERGY_VIEW',
    'FINANCE_VIEW', 'REPORT_VIEW', 'REPORT_EXPORT',
    'USER_VIEW', 'ROLE_VIEW', 'AUDIT_LOG_VIEW'
) WHERE r.name = 'AUDITOR'
ON CONFLICT DO NOTHING;

-- DRIVER: Minimal self-service session visibility
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'DASHBOARD_VIEW', 'SITE_VIEW', 'CHARGER_VIEW', 'SESSION_VIEW', 'SESSION_START', 'SESSION_STOP'
) WHERE r.name = 'DRIVER'
ON CONFLICT DO NOTHING;

-- 5. Backfill organization & user_roles for existing V2 users
UPDATE users
SET organization_id = 'a0000000-0000-0000-0000-000000000001',
    enabled = (status = 'ACTIVE')
WHERE organization_id IS NULL;

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, u.role_id FROM users u WHERE u.role_id IS NOT NULL
ON CONFLICT DO NOTHING;

-- 6. Seed Sample Users for All Enterprise Roles (Password: 'password123')
INSERT INTO users (id, email, password_hash, full_name, phone_number, role_id, organization_id, status, enabled, created_at, updated_at, version)
VALUES
    ('55555555-5555-5555-5555-555555555555', 'orgadmin@orelse.com',
     '$2a$10$5A8h0fmUvRSEYBmLDUgqWOobulRf3g5Ws/d4nS4bA99qh6efQKWna',
     'Priya Nair (Org Admin)', '+91 9876543214',
     (SELECT id FROM roles WHERE name = 'ORGANIZATION_ADMIN'),
     'a0000000-0000-0000-0000-000000000001', 'ACTIVE', TRUE, NOW(), NOW(), 0),

    ('66666666-6666-6666-6666-666666666666', 'sitemgr@orelse.com',
     '$2a$10$5A8h0fmUvRSEYBmLDUgqWOobulRf3g5Ws/d4nS4bA99qh6efQKWna',
     'Arjun Verma (Site Manager)', '+91 9876543215',
     (SELECT id FROM roles WHERE name = 'SITE_MANAGER'),
     'a0000000-0000-0000-0000-000000000001', 'ACTIVE', TRUE, NOW(), NOW(), 0),

    ('77777777-7777-7777-7777-777777777777', 'finance@orelse.com',
     '$2a$10$5A8h0fmUvRSEYBmLDUgqWOobulRf3g5Ws/d4nS4bA99qh6efQKWna',
     'Kavita Rao (Finance Viewer)', '+91 9876543216',
     (SELECT id FROM roles WHERE name = 'FINANCE_VIEWER'),
     'a0000000-0000-0000-0000-000000000001', 'ACTIVE', TRUE, NOW(), NOW(), 0),

    ('88888888-8888-8888-8888-888888888888', 'auditor@orelse.com',
     '$2a$10$5A8h0fmUvRSEYBmLDUgqWOobulRf3g5Ws/d4nS4bA99qh6efQKWna',
     'Suresh Kulkarni (Compliance Auditor)', '+91 9876543217',
     (SELECT id FROM roles WHERE name = 'AUDITOR'),
     'a0000000-0000-0000-0000-000000000001', 'ACTIVE', TRUE, NOW(), NOW(), 0),

    ('99999999-9999-9999-9999-999999999999', 'metroadmin@metrocorp.com',
     '$2a$10$5A8h0fmUvRSEYBmLDUgqWOobulRf3g5Ws/d4nS4bA99qh6efQKWna',
     'Rohan Joshi (Metro Org Admin)', '+91 9876543218',
     (SELECT id FROM roles WHERE name = 'ORGANIZATION_ADMIN'),
     'a0000000-0000-0000-0000-000000000002', 'ACTIVE', TRUE, NOW(), NOW(), 0)
ON CONFLICT (email) DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, u.role_id FROM users u WHERE u.role_id IS NOT NULL
ON CONFLICT DO NOTHING;

-- 7. Seed Resource-Level Assignments for Site Manager & Fleet Manager
INSERT INTO user_site_access (user_id, site_id, assigned_by)
VALUES
    ('66666666-6666-6666-6666-666666666666', '10000000-0000-0000-0000-000000000001', '11111111-1111-1111-1111-111111111111'),
    ('66666666-6666-6666-6666-666666666666', '10000000-0000-0000-0000-000000000002', '11111111-1111-1111-1111-111111111111')
ON CONFLICT DO NOTHING;

INSERT INTO user_fleet_access (user_id, fleet_id, assigned_by)
VALUES
    ('22222222-2222-2222-2222-222222222222', '40000000-0000-0000-0000-000000000001', '11111111-1111-1111-1111-111111111111')
ON CONFLICT DO NOTHING;
