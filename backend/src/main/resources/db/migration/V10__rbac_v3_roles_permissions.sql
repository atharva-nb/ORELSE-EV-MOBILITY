-- ============================================================================
-- V10: RBAC alignment with Technical Design V3 (§9)
--  * Adds organization type and user type (additive, defaulted columns)
--  * Adds roles CPO_ADMIN, HOST, DISCOM_OFFICER
--  * Adds the V3 permission catalogue (permissions for modules delivered in later
--    phases are declared now so the role matrix is complete and reviewable)
--  * Grants permissions per the V3 role-permission matrix
--  * Narrows DRIVER to self-service permissions (security fix, see recovery notes
--    in docs/DATABASE_MIGRATIONS.md)
-- Idempotent: every insert uses ON CONFLICT, every column uses IF NOT EXISTS.
-- No user accounts are created, deleted or re-keyed.
-- ============================================================================

-- 1. Organization type ---------------------------------------------------------
ALTER TABLE organizations ADD COLUMN IF NOT EXISTS org_type VARCHAR(30) NOT NULL DEFAULT 'CPO';
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_organizations_org_type') THEN
        ALTER TABLE organizations ADD CONSTRAINT chk_organizations_org_type
            CHECK (org_type IN ('PLATFORM', 'CPO', 'HOST_BUSINESS', 'DISCOM', 'FLEET'));
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_organizations_org_type ON organizations(org_type);

-- 2. User type -----------------------------------------------------------------
ALTER TABLE users ADD COLUMN IF NOT EXISTS user_type VARCHAR(20) NOT NULL DEFAULT 'STAFF';
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_user_type') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_user_type
            CHECK (user_type IN ('STAFF', 'DRIVER', 'HOST', 'DISCOM'));
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_users_user_type ON users(user_type);

-- Backfill: accounts whose only role is DRIVER are driver accounts.
UPDATE users u SET user_type = 'DRIVER'
WHERE u.user_type = 'STAFF'
  AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
              WHERE ur.user_id = u.id AND r.name = 'DRIVER')
  AND NOT EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                  WHERE ur.user_id = u.id AND r.name <> 'DRIVER');

-- 3. New roles -----------------------------------------------------------------
INSERT INTO roles (id, name, description, created_at, updated_at, version) VALUES
    ('00000000-0000-0000-0000-000000000009', 'CPO_ADMIN', 'Manages charging operations, sites, chargers, onboarding and operational users within the assigned organization', NOW(), NOW(), 0),
    ('00000000-0000-0000-0000-000000000010', 'HOST', 'Property owner: manages own host profile, properties, documents and applications only', NOW(), NOW(), 0),
    ('00000000-0000-0000-0000-000000000011', 'DISCOM_OFFICER', 'DISCOM staff: reviews and decides electricity requests within assigned DISCOM regions', NOW(), NOW(), 0)
ON CONFLICT (name) DO NOTHING;

-- 4. New permissions -------------------------------------------------------------
INSERT INTO permissions (id, name, module, description, created_at, updated_at, version) VALUES
    ('b0000000-0000-0000-0000-000000000120', 'ORGANIZATION_VIEW', 'ORGANIZATIONS', 'View organization details', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000121', 'ORGANIZATION_MANAGE', 'ORGANIZATIONS', 'Create and configure organizations (platform level)', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000125', 'SETTINGS_MANAGE', 'SETTINGS', 'Manage platform and organization settings', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000130', 'LIVE_OPS_VIEW', 'OPERATIONS', 'View the live operations dashboard for permitted sites', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000131', 'SESSION_RECONCILE', 'OPERATIONS', 'Resolve charging sessions that need reconciliation', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000132', 'DRIVER_PII_VIEW', 'OPERATIONS', 'View unmasked driver personal data (audited)', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000140', 'HOST_PROFILE_MANAGE_OWN', 'HOST', 'Manage own host profile', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000141', 'PROPERTY_MANAGE_OWN', 'HOST', 'Register and manage own properties', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000142', 'HOST_APPLICATION_SUBMIT', 'HOST', 'Submit and withdraw own host applications', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000150', 'HOST_APPLICATION_VIEW', 'HOST_ONBOARDING', 'View host applications within scope', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000151', 'HOST_APPLICATION_REVIEW', 'HOST_ONBOARDING', 'Record the ORELSE approval decision on host applications', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000152', 'HOST_MILESTONE_MANAGE', 'HOST_ONBOARDING', 'Update inspection, installation and onboarding milestones', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000153', 'SITE_ACTIVATE', 'HOST_ONBOARDING', 'Activate a host site after all checks pass', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000154', 'CMS_REGISTRATION_MANAGE', 'HOST_ONBOARDING', 'Track charger registration in the CMS', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000160', 'DISCOM_VIEW', 'DISCOM', 'View DISCOM master data and requests within scope', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000161', 'DISCOM_MANAGE', 'DISCOM', 'Manage DISCOM master data, regions, officers and integration settings', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000162', 'DISCOM_REQUEST_CREATE', 'DISCOM', 'Create electricity connection and load requests', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000163', 'DISCOM_REQUEST_DECIDE', 'DISCOM', 'Approve, reject or request information on DISCOM requests in assigned regions', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000164', 'DISCOM_TARIFF_MANAGE', 'DISCOM', 'Maintain DISCOM tariff reference profiles (not used for driver billing)', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000170', 'ELEC_CONNECTION_VIEW', 'ENERGY_UTILITY', 'View electricity connections within scope', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000171', 'ELEC_CONNECTION_MANAGE', 'ENERGY_UTILITY', 'Create and update electricity connections within scope', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000172', 'UTILITY_METER_VIEW', 'ENERGY_UTILITY', 'View utility meters and readings within scope', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000173', 'UTILITY_METER_MANAGE', 'ENERGY_UTILITY', 'Record utility meters and readings within scope', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000180', 'DRIVER_PROFILE_MANAGE_OWN', 'DRIVER', 'Manage own driver profile', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000181', 'DRIVER_VEHICLE_MANAGE_OWN', 'DRIVER', 'Manage own vehicles and favourites', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000182', 'DRIVER_SESSION_VIEW_OWN', 'DRIVER', 'View own charging sessions and receipts', NOW(), NOW(), 0),

    ('b0000000-0000-0000-0000-000000000190', 'DOCUMENT_UPLOAD_OWN', 'DOCUMENTS', 'Upload documents for own records', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000191', 'DOCUMENT_VIEW', 'DOCUMENTS', 'View documents within scope', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000192', 'DOCUMENT_VERIFY', 'DOCUMENTS', 'Verify or reject submitted documents', NOW(), NOW(), 0)
ON CONFLICT (name) DO NOTHING;

-- 5. Grants -------------------------------------------------------------------------
-- Helper pattern: grant a named list of permissions to one role.

-- SUPER_ADMIN: every permission.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p WHERE r.name = 'SUPER_ADMIN'
ON CONFLICT DO NOTHING;

-- ORGANIZATION_ADMIN: organization-level administration (existing grants kept).
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'ORGANIZATION_VIEW', 'SETTINGS_MANAGE', 'LIVE_OPS_VIEW', 'SESSION_RECONCILE', 'DRIVER_PII_VIEW',
    'ELEC_CONNECTION_VIEW', 'ELEC_CONNECTION_MANAGE', 'UTILITY_METER_VIEW', 'UTILITY_METER_MANAGE',
    'DISCOM_VIEW', 'DISCOM_REQUEST_CREATE', 'DOCUMENT_VIEW'
) WHERE r.name = 'ORGANIZATION_ADMIN'
ON CONFLICT DO NOTHING;

-- CPO_ADMIN: charging operations within the organization.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'DASHBOARD_VIEW', 'ORGANIZATION_VIEW',
    'SITE_VIEW', 'SITE_CREATE', 'SITE_UPDATE', 'SITE_DELETE',
    'CHARGER_VIEW', 'CHARGER_CREATE', 'CHARGER_UPDATE', 'CHARGER_STATUS_UPDATE', 'TARIFF_VIEW', 'TARIFF_MANAGE',
    'SESSION_VIEW', 'SESSION_START', 'SESSION_STOP', 'SESSION_UNLOCK', 'SESSION_RECONCILE',
    'LIVE_OPS_VIEW', 'DRIVER_PII_VIEW', 'VEHICLE_VIEW', 'FLEET_VIEW',
    'ENERGY_VIEW', 'METER_READING_INGEST', 'REPORT_VIEW', 'REPORT_EXPORT', 'FINANCE_VIEW',
    'USER_VIEW', 'USER_CREATE', 'USER_UPDATE', 'USER_STATUS_UPDATE', 'USER_ACCESS_ASSIGN', 'ROLE_VIEW',
    'AUDIT_LOG_VIEW', 'NOTIFICATION_VIEW', 'NOTIFICATION_PREFERENCE_MANAGE',
    'HOST_APPLICATION_VIEW', 'HOST_APPLICATION_REVIEW', 'HOST_MILESTONE_MANAGE', 'SITE_ACTIVATE', 'CMS_REGISTRATION_MANAGE',
    'DISCOM_VIEW', 'DISCOM_REQUEST_CREATE', 'ELEC_CONNECTION_VIEW', 'ELEC_CONNECTION_MANAGE',
    'UTILITY_METER_VIEW', 'UTILITY_METER_MANAGE', 'DOCUMENT_VIEW', 'DOCUMENT_VERIFY'
) WHERE r.name = 'CPO_ADMIN'
ON CONFLICT DO NOTHING;

-- SITE_MANAGER: additions for assigned sites.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'LIVE_OPS_VIEW', 'SESSION_RECONCILE', 'HOST_MILESTONE_MANAGE', 'ELEC_CONNECTION_VIEW',
    'UTILITY_METER_VIEW', 'DISCOM_REQUEST_CREATE', 'DOCUMENT_VIEW'
) WHERE r.name = 'SITE_MANAGER'
ON CONFLICT DO NOTHING;

-- EV_OPERATOR: additions for assigned sites.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN ('LIVE_OPS_VIEW', 'ELEC_CONNECTION_VIEW')
WHERE r.name = 'EV_OPERATOR'
ON CONFLICT DO NOTHING;

-- FLEET_MANAGER: live view of own fleet sessions.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN ('LIVE_OPS_VIEW')
WHERE r.name = 'FLEET_MANAGER'
ON CONFLICT DO NOTHING;

-- AUDITOR: read-only visibility of new areas.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'ORGANIZATION_VIEW', 'LIVE_OPS_VIEW', 'DRIVER_PII_VIEW', 'DISCOM_VIEW', 'ELEC_CONNECTION_VIEW',
    'UTILITY_METER_VIEW', 'HOST_APPLICATION_VIEW', 'DOCUMENT_VIEW'
) WHERE r.name = 'AUDITOR'
ON CONFLICT DO NOTHING;

-- HOST: own records only (ownership enforced in services).
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'HOST_PROFILE_MANAGE_OWN', 'PROPERTY_MANAGE_OWN', 'HOST_APPLICATION_SUBMIT', 'HOST_APPLICATION_VIEW',
    'DOCUMENT_UPLOAD_OWN', 'NOTIFICATION_VIEW'
) WHERE r.name = 'HOST'
ON CONFLICT DO NOTHING;

-- DISCOM_OFFICER: assigned DISCOM regions only (region scope enforced in services).
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'DISCOM_VIEW', 'DISCOM_REQUEST_DECIDE', 'DISCOM_TARIFF_MANAGE', 'ELEC_CONNECTION_VIEW',
    'UTILITY_METER_VIEW', 'UTILITY_METER_MANAGE', 'HOST_APPLICATION_VIEW', 'DOCUMENT_VIEW', 'NOTIFICATION_VIEW'
) WHERE r.name = 'DISCOM_OFFICER'
ON CONFLICT DO NOTHING;

-- DRIVER: self-service only.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'DRIVER_PROFILE_MANAGE_OWN', 'DRIVER_VEHICLE_MANAGE_OWN', 'DRIVER_SESSION_VIEW_OWN'
) WHERE r.name = 'DRIVER'
ON CONFLICT DO NOTHING;

-- Security fix: DRIVER previously held organization-wide B2B read permissions
-- (dashboard KPIs incl. revenue, all sites, all chargers). Drivers keep their own
-- sessions (SESSION_VIEW/START/STOP are self-scoped in services) and notifications.
DELETE FROM role_permissions rp
USING roles r, permissions p
WHERE rp.role_id = r.id AND rp.permission_id = p.id
  AND r.name = 'DRIVER'
  AND p.name IN ('DASHBOARD_VIEW', 'SITE_VIEW', 'CHARGER_VIEW');
