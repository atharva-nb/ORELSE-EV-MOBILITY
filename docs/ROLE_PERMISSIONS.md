# Roles and Permissions (Phase 2)

Source of truth: the `roles`, `permissions` and `role_permissions` tables, seeded by Flyway V8, V9 and V10. Generated from the dev database on 2026-12-14 after V12. The backend checks permissions with `@PreAuthorize`, then checks scope (organization / site / fleet / owner / region) in the services through `AccessControlService`. The frontend reads the same permissions from `GET /api/v1/auth/me` and only uses them to hide navigation and actions.

## Roles

| Abbr | Role | Responsibility | Data scope (enforced in services) |
|---|---|---|---|
| SA | SUPER_ADMIN | Platform administration | Everything |
| OA | ORGANIZATION_ADMIN | Organization users, settings, operations | Own organization |
| CPO | CPO_ADMIN | Charging operations, onboarding, operational users | Own organization |
| SM | SITE_MANAGER | Manages assigned sites | Assigned sites only |
| EVO | EV_OPERATOR | Operates assigned sites | Assigned sites only (none assigned = nothing visible) |
| FM | FLEET_MANAGER | Fleet vehicles and sessions | Assigned fleets only |
| FV | FINANCE_VIEWER | Read-only finance status | Own organization, read-only |
| AUD | AUDITOR | Read-only audit and operations | Own organization, read-only |
| HOST | HOST | Own host profile, properties, applications | Own records only (`assertOwnedByCurrentUser`) |
| DO | DISCOM_OFFICER | Decides DISCOM requests | Assigned DISCOM regions only (`assertDiscomRegionAccess`; Phase 3 supplies assignments; denies all until then) |
| DRV | DRIVER | Own profile, vehicles, sessions | Own records only; no organization needed |

A HOST is never a CPO or operator: the role holds no site, charger or session permissions.

## Grant rules (`RoleGrantPolicy`)

1. No user can change their own roles, organization, site/fleet access or account status.
2. Only SUPER_ADMIN can grant SUPER_ADMIN.
3. Other administrators can grant a role only if they already hold every permission in it.
4. Administrators can manage (edit, deactivate) only users whose roles they could grant.
5. Only SUPER_ADMIN holds `ROLE_MANAGE` (editing role permissions) and `ORGANIZATION_MANAGE`.
6. *(Phase 3, V13)* **Delegated assignment.** A holder of `ROLE_ASSIGN_DELEGATED` may also assign a role it does not fully hold, if all three conditions hold:
   - a `role_assignment_rules` row exists for one of its roles and the target role;
   - the role is not SUPER_ADMIN, DISCOM_OFFICER, HOST or DRIVER (those are SUPER_ADMIN-only);
   - every permission the grantor lacks is on the fixed ceiling list (`HOST_MILESTONE_MANAGE`, `HOST_APPLICATION_VIEW`).

   Assigning a role never adds that role's permissions to the grantor. Seeded rules: ORGANIZATION_ADMIN → SITE_MANAGER, EV_OPERATOR, FLEET_MANAGER, FINANCE_VIEWER, AUDITOR. `GET /api/v1/roles/assignable` returns the roles the current user may assign.

7. *(Phase 3 closure)* **Passwords belong to their owner.** Only SUPER_ADMIN may set a password for another account (break-glass, audited). Every other administrator onboards people by **invitation**. Inviting needs `USER_CREATE` and passes rules 1–6 for the invited roles, organization, sites and fleets. Revoking or re-issuing an invitation needs the same authority as managing that user.

**DISCOM scope (Phase 3).**
- **DISCOM_OFFICER:** the regions it is assigned to in `discom_officer_regions`, plus every descendant region, and only within its DISCOMs. It cannot create or edit tenant connections.
- **Tenant roles:** connections and requests of their own organization. Site-scoped roles see only their assigned sites.
- **Out-of-scope reads** return 404.

All role, access, status and organization changes are written to `audit_logs`, which is append-only.

## Matrix

Permissions for modules not built yet (DISCOM, host onboarding, documents, driver self-service) are seeded now so the whole matrix can be reviewed; no endpoint uses them until those phases.

| Module | Permission | SA | OA | CPO | SM | EVO | FM | FV | AUD | HOST | DO | DRV |
|---|---|:-:|:-:|:-:|:-:|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| AUDIT_LOGS | `AUDIT_LOG_VIEW` | ✓ | ✓ | ✓ |  |  |  |  | ✓ |  |  |  |
| CHARGERS | `CHARGER_CREATE` | ✓ | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |
| CHARGERS | `CHARGER_STATUS_UPDATE` | ✓ | ✓ | ✓ | ✓ | ✓ |  |  |  |  |  |  |
| CHARGERS | `CHARGER_UPDATE` | ✓ | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |
| CHARGERS | `CHARGER_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |  | ✓ |  |  |  |
| CHARGERS | `TARIFF_MANAGE` | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |  |
| CHARGERS | `TARIFF_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |  | ✓ |  |  |  |
| DASHBOARD | `DASHBOARD_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |  |  |  |
| DISCOM | `DISCOM_MANAGE` | ✓ |  |  |  |  |  |  |  |  |  |  |
| DISCOM | `DISCOM_REQUEST_CREATE` | ✓ | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |
| DISCOM | `DISCOM_REQUEST_DECIDE` | ✓ |  |  |  |  |  |  |  |  | ✓ |  |
| DISCOM | `DISCOM_TARIFF_MANAGE` | ✓ |  |  |  |  |  |  |  |  | ✓ |  |
| DISCOM | `DISCOM_VIEW` | ✓ | ✓ | ✓ |  |  |  |  | ✓ |  | ✓ |  |
| DOCUMENTS | `DOCUMENT_UPLOAD_OWN` | ✓ |  |  |  |  |  |  |  | ✓ |  |  |
| DOCUMENTS | `DOCUMENT_VERIFY` | ✓ |  | ✓ |  |  |  |  |  |  |  |  |
| DOCUMENTS | `DOCUMENT_VIEW` | ✓ | ✓ | ✓ | ✓ |  |  |  | ✓ |  | ✓ |  |
| DRIVER | `DRIVER_PROFILE_MANAGE_OWN` | ✓ |  |  |  |  |  |  |  |  |  | ✓ |
| DRIVER | `DRIVER_SESSION_VIEW_OWN` | ✓ |  |  |  |  |  |  |  |  |  | ✓ |
| DRIVER | `DRIVER_VEHICLE_MANAGE_OWN` | ✓ |  |  |  |  |  |  |  |  |  | ✓ |
| ENERGY_REPORTS | `ENERGY_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |  | ✓ |  |  |  |
| ENERGY_REPORTS | `METER_READING_INGEST` | ✓ | ✓ | ✓ | ✓ | ✓ |  |  |  |  |  |  |
| ENERGY_REPORTS | `REPORT_EXPORT` | ✓ | ✓ | ✓ | ✓ |  | ✓ | ✓ | ✓ |  |  |  |
| ENERGY_REPORTS | `REPORT_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |  |  |  |
| ENERGY_UTILITY | `ELEC_CONNECTION_MANAGE` | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |  |
| ENERGY_UTILITY | `ELEC_CONNECTION_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ |  |  | ✓ |  | ✓ |  |
| ENERGY_UTILITY | `UTILITY_METER_MANAGE` | ✓ | ✓ | ✓ |  |  |  |  |  |  | ✓ |  |
| ENERGY_UTILITY | `UTILITY_METER_VIEW` | ✓ | ✓ | ✓ | ✓ |  |  |  | ✓ |  | ✓ |  |
| FINANCE | `FINANCE_REFUND` | ✓ | ✓ |  |  |  |  |  |  |  |  |  |
| FINANCE | `FINANCE_SYNC_TRIGGER` | ✓ | ✓ |  |  |  |  |  |  |  |  |  |
| FINANCE | `FINANCE_VIEW` | ✓ | ✓ | ✓ |  |  |  | ✓ | ✓ |  |  |  |
| FLEETS | `FLEET_ASSIGN` | ✓ | ✓ |  |  |  | ✓ |  |  |  |  |  |
| FLEETS | `FLEET_CREATE` | ✓ | ✓ |  |  |  |  |  |  |  |  |  |
| FLEETS | `FLEET_UPDATE` | ✓ | ✓ |  |  |  | ✓ |  |  |  |  |  |
| FLEETS | `FLEET_VIEW` | ✓ | ✓ | ✓ |  |  | ✓ |  | ✓ |  |  |  |
| HOST | `HOST_APPLICATION_SUBMIT` | ✓ |  |  |  |  |  |  |  | ✓ |  |  |
| HOST | `HOST_PROFILE_MANAGE_OWN` | ✓ |  |  |  |  |  |  |  | ✓ |  |  |
| HOST | `PROPERTY_MANAGE_OWN` | ✓ |  |  |  |  |  |  |  | ✓ |  |  |
| HOST_ONBOARDING | `CMS_REGISTRATION_MANAGE` | ✓ |  | ✓ |  |  |  |  |  |  |  |  |
| HOST_ONBOARDING | `HOST_APPLICATION_REVIEW` | ✓ |  | ✓ |  |  |  |  |  |  |  |  |
| HOST_ONBOARDING | `HOST_APPLICATION_VIEW` | ✓ |  | ✓ |  |  |  |  | ✓ | ✓ | ✓ |  |
| HOST_ONBOARDING | `HOST_MILESTONE_MANAGE` | ✓ |  | ✓ | ✓ |  |  |  |  |  |  |  |
| HOST_ONBOARDING | `SITE_ACTIVATE` | ✓ |  | ✓ |  |  |  |  |  |  |  |  |
| NOTIFICATIONS | `NOTIFICATION_PREFERENCE_MANAGE` | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |  |
| NOTIFICATIONS | `NOTIFICATION_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| OPERATIONS | `DRIVER_PII_VIEW` | ✓ | ✓ | ✓ |  |  |  |  | ✓ |  |  |  |
| OPERATIONS | `LIVE_OPS_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |  | ✓ |  |  |  |
| OPERATIONS | `SESSION_RECONCILE` | ✓ | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |
| ORGANIZATIONS | `ORGANIZATION_MANAGE` | ✓ |  |  |  |  |  |  |  |  |  |  |
| ORGANIZATIONS | `ORGANIZATION_VIEW` | ✓ | ✓ | ✓ |  |  |  |  | ✓ |  |  |  |
| ROLES | `ROLE_MANAGE` | ✓ |  |  |  |  |  |  |  |  |  |  |
| ROLES | `ROLE_VIEW` | ✓ | ✓ | ✓ |  |  |  |  | ✓ |  |  |  |
| SESSIONS | `SESSION_START` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |  |  |  |  | ✓ |
| SESSIONS | `SESSION_STOP` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |  |  |  |  | ✓ |
| SESSIONS | `SESSION_UNLOCK` | ✓ | ✓ | ✓ | ✓ | ✓ |  |  |  |  |  |  |
| SESSIONS | `SESSION_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |  | ✓ |  |  | ✓ |
| SETTINGS | `SETTINGS_MANAGE` | ✓ | ✓ |  |  |  |  |  |  |  |  |  |
| SITES | `SITE_CREATE` | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |  |
| SITES | `SITE_DELETE` | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |  |
| SITES | `SITE_UPDATE` | ✓ | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |
| SITES | `SITE_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |  | ✓ |  |  |  |
| USERS | `USER_ACCESS_ASSIGN` | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |  |
| USERS | `USER_CREATE` | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |  |
| USERS | `USER_STATUS_UPDATE` | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |  |
| USERS | `USER_UPDATE` | ✓ | ✓ | ✓ |  |  |  |  |  |  |  |  |
| USERS | `USER_VIEW` | ✓ | ✓ | ✓ |  |  |  |  | ✓ |  |  |  |
| VEHICLES | `VEHICLE_CREATE` | ✓ | ✓ |  |  |  | ✓ |  |  |  |  |  |
| VEHICLES | `VEHICLE_UPDATE` | ✓ | ✓ |  |  |  | ✓ |  |  |  |  |  |
| VEHICLES | `VEHICLE_VIEW` | ✓ | ✓ | ✓ |  |  | ✓ |  | ✓ |  |  |  |
| | **Total** | 68 | 50 | 48 | 24 | 15 | 18 | 5 | 23 | 6 | 9 | 7 |

## Carried forward (mandatory V3 corrections, Phase 6)

- `CHARGER_STATUS_UPDATE` still lets users overwrite connector status manually. V3 makes the CMS authoritative; this permission and endpoint get reworked in Phase 6.
- `FINANCE_REFUND` is still granted to SA and OA. Refunds belong to Finance; the local refund path is removed in Phase 6 after its dependencies are mapped.

## Phase 4 (2026-12-15)

No permissions or role grants changed. The existing V10 host permissions are now enforced by endpoints. HOST sees only its own records. Reviewers (CPO_ADMIN, SITE_MANAGER, SUPER_ADMIN) are limited to their organization, can never act on their own application, and DISCOM officers are read-only within their regions. ORGANIZATION_ADMIN still has no host permissions.
