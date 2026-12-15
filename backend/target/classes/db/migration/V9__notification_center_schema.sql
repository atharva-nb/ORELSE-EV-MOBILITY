-- ============================================================================
-- V9: Enterprise Notification Center (Scoped Alerts, User Read States,
--     and Organization Notification Preferences)
-- ============================================================================

-- 1. Notification events table
CREATE TABLE IF NOT EXISTS notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID REFERENCES organizations(id) ON DELETE SET NULL,
    site_id UUID REFERENCES sites(id) ON DELETE SET NULL,
    fleet_id UUID REFERENCES fleets(id) ON DELETE SET NULL,
    target_user_id UUID REFERENCES users(id) ON DELETE CASCADE,
    category VARCHAR(40) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'INFO',
    title VARCHAR(200) NOT NULL,
    message TEXT NOT NULL,
    reference_type VARCHAR(60),
    reference_id VARCHAR(100),
    required_permission VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_notifications_org_created ON notifications(organization_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_category ON notifications(category);
CREATE INDEX IF NOT EXISTS idx_notifications_site ON notifications(site_id);
CREATE INDEX IF NOT EXISTS idx_notifications_fleet ON notifications(fleet_id);
CREATE INDEX IF NOT EXISTS idx_notifications_target_user ON notifications(target_user_id);
CREATE INDEX IF NOT EXISTS idx_notifications_ref ON notifications(reference_type, reference_id);

-- 2. Per-user read/unread state tracking
CREATE TABLE IF NOT EXISTS notification_user_states (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    notification_id UUID NOT NULL REFERENCES notifications(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_notification_user_state UNIQUE (notification_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_notif_user_state_user_read ON notification_user_states(user_id, is_read);
CREATE INDEX IF NOT EXISTS idx_notif_user_state_notif ON notification_user_states(notification_id);

-- 3. Admin-configurable per-organization notification preferences
CREATE TABLE IF NOT EXISTS notification_preferences (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    category VARCHAR(40) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    min_severity VARCHAR(20) NOT NULL DEFAULT 'INFO',
    offline_threshold_seconds INTEGER NOT NULL DEFAULT 180,
    updated_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_notif_pref_org_category UNIQUE (organization_id, category)
);

CREATE INDEX IF NOT EXISTS idx_notif_pref_org ON notification_preferences(organization_id);

-- 4. Seed Notification permissions & assign to RBAC roles
INSERT INTO permissions (id, name, module, description, created_at, updated_at, version)
VALUES
    ('b0000000-0000-0000-0000-000000000110', 'NOTIFICATION_VIEW', 'NOTIFICATIONS', 'View scoped notifications and manage personal read/unread status', NOW(), NOW(), 0),
    ('b0000000-0000-0000-0000-000000000111', 'NOTIFICATION_PREFERENCE_MANAGE', 'NOTIFICATIONS', 'Configure organization notification categories and alert thresholds', NOW(), NOW(), 0)
ON CONFLICT (name) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.name = 'NOTIFICATION_VIEW'
WHERE r.name IN ('SUPER_ADMIN', 'ORGANIZATION_ADMIN', 'SITE_MANAGER', 'EV_OPERATOR', 'FLEET_MANAGER', 'FINANCE_VIEWER', 'AUDITOR', 'DRIVER')
ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.name = 'NOTIFICATION_PREFERENCE_MANAGE'
WHERE r.name IN ('SUPER_ADMIN', 'ORGANIZATION_ADMIN')
ON CONFLICT DO NOTHING;

-- 5. Seed default notification preferences for seeded organizations
INSERT INTO notification_preferences (organization_id, category, enabled, min_severity, offline_threshold_seconds, created_at, updated_at, version)
SELECT o.id, c.category, TRUE, 'INFO', 180, NOW(), NOW(), 0
FROM organizations o
CROSS JOIN (
    VALUES ('CHARGER_OFFLINE'), ('CHARGER_FAULT'), ('SESSION_COMPLETED'), ('INTEGRATION_FAILURE')
) AS c(category)
ON CONFLICT (organization_id, category) DO NOTHING;

-- 6. Seed initial sample notifications across organizations & scopes
INSERT INTO notifications (id, organization_id, site_id, fleet_id, target_user_id, category, severity, title, message, reference_type, reference_id, required_permission, created_at)
VALUES
    ('c0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', NULL, NULL,
     'CHARGER_OFFLINE', 'WARNING', 'Charger Heartbeat Timeout Detected',
     'Charger CP-BLR-102 at Electronic City EV Mobility Campus missed scheduled heartbeat telemetry.',
     'CHARGER', '20000000-0000-0000-0000-000000000002', 'CHARGER_VIEW', NOW() - INTERVAL '45 minutes'),

    ('c0000000-0000-0000-0000-000000000002', 'a0000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', NULL, NULL,
     'CHARGER_FAULT', 'CRITICAL', 'Connector Ground Fault Alert',
     'Connector #1 on ABB Terra 124 (CP-BLR-101) reported a transient over-current fault check.',
     'CHARGER', '20000000-0000-0000-0000-000000000001', 'CHARGER_VIEW', NOW() - INTERVAL '25 minutes'),

    ('c0000000-0000-0000-0000-000000000003', 'a0000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', '40000000-0000-0000-0000-000000000001', NULL,
     'SESSION_COMPLETED', 'INFO', 'Fleet Charging Session Completed',
     'Logix Green Express fleet vehicle completed charging session at Electronic City EV Mobility Campus.',
     'CHARGING_SESSION', 'SITE-BLR-01', 'SESSION_VIEW', NOW() - INTERVAL '15 minutes'),

    ('c0000000-0000-0000-0000-000000000004', 'a0000000-0000-0000-0000-000000000001', NULL, NULL, NULL,
     'INTEGRATION_FAILURE', 'CRITICAL', 'Southbound Finance Settlement Warning',
     'A billing invoice webhook requires reconciliation review in Finance Integration.',
     'FINANCE_SYNC', 'OUTBOX-REVIEW', 'FINANCE_VIEW', NOW() - INTERVAL '10 minutes'),

    ('c0000000-0000-0000-0000-000000000005', 'a0000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000099', NULL, NULL,
     'CHARGER_OFFLINE', 'WARNING', 'Metro Partner Depot Telemetry Offline',
     'Charger telemetry offline at Metro Partner Depot West (SITE-MTR-01).',
     'SITE', '10000000-0000-0000-0000-000000000099', 'CHARGER_VIEW', NOW() - INTERVAL '5 minutes')
ON CONFLICT (id) DO NOTHING;
