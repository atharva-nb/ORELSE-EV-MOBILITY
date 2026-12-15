-- V13: least-privilege role delegation (Phase 3, replaces the rejected "give ORGANIZATION_ADMIN
-- HOST_MILESTONE_MANAGE + HOST_APPLICATION_VIEW" proposal).
--
-- An administrator normally may grant a role only if it holds every permission of that role
-- (RoleGrantPolicy subset rule). This migration adds an explicit, reviewable delegation path:
--   * permission ROLE_ASSIGN_DELEGATED: may assign roles listed in role_assignment_rules even if
--     the role carries a small, code-defined set of delegable permissions the admin does not hold;
--   * role_assignment_rules: which grantor role may assign which role.
-- The administrator's own permissions do not change. Additive only; no existing row is modified.

INSERT INTO permissions (id, name, module, description, created_at, updated_at, version)
VALUES ('b0000000-0000-0000-0000-000000000193', 'ROLE_ASSIGN_DELEGATED', 'USERS',
        'Assign roles listed in role_assignment_rules to users in own organization, without holding their delegable permissions',
        now(), now(), 0)
ON CONFLICT (name) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name IN ('SUPER_ADMIN', 'ORGANIZATION_ADMIN') AND p.name = 'ROLE_ASSIGN_DELEGATED'
ON CONFLICT DO NOTHING;

CREATE TABLE role_assignment_rules (
    id                 UUID PRIMARY KEY,
    grantor_role_id    UUID NOT NULL REFERENCES roles (id),
    assignable_role_id UUID NOT NULL REFERENCES roles (id),
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version            BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_role_assignment_rule UNIQUE (grantor_role_id, assignable_role_id),
    CONSTRAINT chk_role_assignment_rule_not_self CHECK (grantor_role_id <> assignable_role_id)
);

-- ORGANIZATION_ADMIN may assign the organization's operational/staff roles. SUPER_ADMIN,
-- CPO_ADMIN, HOST, DISCOM_OFFICER and DRIVER are deliberately absent.
INSERT INTO role_assignment_rules (id, grantor_role_id, assignable_role_id)
SELECT ('c0000000-0000-0000-0000-0000000001' || lpad(row_number() OVER (ORDER BY a.name)::text, 2, '0'))::uuid, g.id, a.id
FROM roles g, roles a
WHERE g.name = 'ORGANIZATION_ADMIN'
  AND a.name IN ('SITE_MANAGER', 'EV_OPERATOR', 'FLEET_MANAGER', 'FINANCE_VIEWER', 'AUDITOR')
ON CONFLICT DO NOTHING;
