# Phase 3 Implementation Report: DISCOM Management (2026-12-14)

**Status: implemented and tested. Awaiting owner review. Phase 4 not started.**

> **Numbering.** "Phase 3" here is the owner's working roadmap (Prompt 3: *PHASE 3 — DISCOM management and integration*). In the V3 design roadmap table (`ORELSE_TECHNICAL_DESIGN_V3.md` §12) the same scope is row **P5 "DISCOM"**. V3's own row "P3" (operator live dashboard) is **not** part of this phase.

Every external integration in this phase is **manual**. No DISCOM API, portal, document exchange or credential was assumed or simulated. Nothing in this phase talks to a CMS or Finance system.

---

## 1. Implemented features and scope

### 1a. Phase 2 role-grant regression (VER-03), resolved without widening Organization Admin's permissions
The previously proposed V13, which would have given Organization Admin `HOST_MILESTONE_MANAGE` and `HOST_APPLICATION_VIEW`, was **not** implemented. Instead, V13 adds a separate delegation policy:

- **New permission `ROLE_ASSIGN_DELEGATED`.** It lets the holder assign a role. It grants none of that role's operational permissions. It is held by SUPER_ADMIN and ORGANIZATION_ADMIN.
- **New table `role_assignment_rules` (grantor role → assignable role).** This is an explicit allow-list. Seeded: ORGANIZATION_ADMIN → SITE_MANAGER, EV_OPERATOR, FLEET_MANAGER, FINANCE_VIEWER, AUDITOR.
- **`RoleGrantPolicy` order of checks:**
  1. SUPER_ADMIN may grant any role.
  2. **SUPER_ADMIN, DISCOM_OFFICER, HOST and DRIVER can only be granted by SUPER_ADMIN.** This is a hard deny-list.
  3. A grantor who holds every permission of the role may grant it. This is the unchanged Phase 2 subset rule.
  4. Otherwise the grantor needs `ROLE_ASSIGN_DELEGATED` **and** a rule for the role **and** every permission it doesn't hold must be on a fixed ceiling list. The ceiling list is currently only `HOST_MILESTONE_MANAGE` and `HOST_APPLICATION_VIEW`. Anything else fails closed. For example, a rule pointing at a role with `SITE_ACTIVATE` is still denied.
- **Unchanged rules.** No one can change their own roles, and grants to users in another organization are denied.
- **New endpoint `GET /api/v1/roles/assignable`.** User Management now takes its role list from this endpoint instead of computing it in the browser.
- **Auditor stays read-only.** It has no `ROLE_ASSIGN_DELEGATED` and no grant rules (tested).
- **Residual risk (owner decision D-P3-3).** An Organization Admin sets the initial password of users it creates. It could therefore sign in as a Site Manager or Auditor it created and use those two ceiling permissions indirectly. Today neither permission is used by any endpoint, so the effect is nil. Invite-based onboarding (the user sets their own password) would close this path, and is recommended before Phase 4 wires those permissions to endpoints.

### 1b. DISCOM module (V3 §4, roadmap P5)
| Area | What exists now |
|---|---|
| Multiple DISCOMs | Code (immutable, validated), name, legal name, state code, status, contacts. Create and edit by `DISCOM_MANAGE` (SUPER_ADMIN). |
| Regions | Four-level hierarchy ZONE → CIRCLE → DIVISION → SUBDIVISION per DISCOM. Level order and cycles are validated. PIN-code mapping per region. |
| Officers | Users holding the DISCOM_OFFICER role are assigned to a DISCOM and to regions. **Scope covers the assigned regions and all their descendants.** Officers can be deactivated. Scope changes are audited. |
| Configuration codes | Per DISCOM: CONNECTION_TYPE, CONSUMER_CATEGORY, REQUEST_TYPE, METER_TYPE, DOCUMENT_TYPE. **No state's codes are hard-coded.** Connections, meters, requests and tariffs only accept the active codes of their own DISCOM. Codes are deactivated, never deleted. |
| Electricity connections | Consumer number (unique per DISCOM), connection type, category, supply voltage, phase, sanctioned load (kW) and/or contract demand (kVA), applied/energized dates. Status flow: APPLIED → ACTIVE (requires the energized date) ↔ DISCONNECTED → CLOSED (terminal). Linked to an organization and, optionally, a site of that organization. |
| Meters and readings | Utility meters (unique per DISCOM), CT/PT ratio, multiplying factor. Readings in kWh, kVAh, kVArh and max demand, from a MANUAL or BILL source. The kWh register may not decrease, readings may not be in the future or before installation, and duplicates are rejected. |
| CSV import | `reading_at,kwh[,kvah,kvarh,max_demand_kva]`, at most 5,000 rows and 2 MB. **All or nothing**: any bad row rejects the whole file. |
| Consumption | For a time range: (last − first register) × multiplying factor, per meter, plus a total. It is labelled as calculated from readings recorded in ORELSE. |
| Tariff profiles | Versioned per consumer category with effective dates. Components are kept as published (a JSON object) with a mandatory source reference such as the tariff order. **Overlapping date ranges are rejected**: the check runs under a lock on the DISCOM row. Maintained by officers of that DISCOM (`DISCOM_TARIFF_MANAGE`). **They are reference data for energy-cost reporting only and are never used for driver pricing.** |
| DISCOM requests | Request types per DISCOM, for example new connection or load enhancement. The workflow is DRAFT → SUBMITTED → ACKNOWLEDGED → UNDER_REVIEW ↔ INFO_REQUESTED → APPROVED/REJECTED → CLOSED, plus CANCELLED. Requester actions need `DISCOM_REQUEST_CREATE` and tenant scope. DISCOM actions need `DISCOM_REQUEST_DECIDE` and the request's region in the officer's scope. Comments are required for REQUEST_INFO, RESPOND, REJECT and CANCEL. The DISCOM's own reference number can be recorded. **Approval never changes the connection's sanctioned load automatically.** |
| Status history | `workflow_history` is a shared, **append-only** table protected by a DB trigger. Every transition is also written to `audit_logs`. |
| Integration adapters | `DiscomAdapter` SPI with `ManualDiscomAdapter`, which reports no capabilities. The registry **rejects DOCUMENT and REST** with a message that they need an official specification and credentials. The integration config stores only the **name** of a credential (a DB CHECK enforces the pattern, so a value like `sk_live_…` is refused). The integration tab shows open errors from the existing `integration_errors` table for target system `DISCOM:<code>`. |
| UI | **DISCOMs**: list, plus a detail view with tabs for regions, configuration codes, officers, tariff references and integration. **Electricity Connections**: list with filters and pagination; detail with status changes, meters, manual readings, CSV import and consumption. **DISCOM Requests**: list with filters; create; detail with only the actions allowed for that user, plus the history timeline. Each screen has loading, empty, error and success states and shows **no sample data**. A "manual – not synced with DISCOM" label appears where relevant. |
| DISCOM officer experience | Role-based within the same B2B portal: officers see only their DISCOMs, regions, connections and requests. There is no separate portal, as V3 recommends. |

### 1c. Small fixes made while verifying
- **Shared `Modal`:** dialogs taller than the screen were clipped and could not be scrolled, so the Save button was unreachable on phones. This was pre-existing and affected every form. The dialog is now capped at the viewport height and its body scrolls. It also has `role="dialog"` and an accessible name.
- **API errors in forms:** field-level validation errors from the backend are now appended to the message shown in forms, instead of only "Request validation failed".
- **Backend errors:** malformed JSON, wrong ID formats and missing parameters now return **400** instead of 500. Concurrent edits (optimistic lock) return **409**.

### Deliberately not implemented (deferred, see §12)
- Electricity documents and uploads (needs the V3 StoragePort, decision D11).
- DOCUMENT and REST adapters.
- Per-DISCOM workflow overrides.
- A separate information-request table: INFO_REQUESTED uses comments in the history.

---

## 2. Files

### Created: backend
- `backend/src/main/resources/db/migration/V13__role_assignment_delegation.sql`
- `backend/src/main/resources/db/migration/V14__discom_module.sql`
- `modules/auth/entity/RoleAssignmentRule.java`, `modules/auth/repository/RoleAssignmentRuleRepository.java`
- `modules/discom/entity/`: `Discom`, `DiscomRegion`, `DiscomRegionPincode`, `DiscomOfficer`, `DiscomOfficerRegion`, `DiscomConfigCode`, `DiscomIntegrationConfig`, `ElectricityConnection`, `UtilityMeter`, `UtilityMeterReading`, `DiscomTariffProfile`, `DiscomRequest`
- `modules/discom/repository/`: one repository for each entity above (12)
- `modules/discom/service/`: `DbDiscomRegionScopeProvider`, `DiscomScope`, `DiscomMasterService`, `ElectricityService`, `DiscomRequestService`
- `modules/discom/dto/DiscomDtos.java`
- `modules/discom/controller/`: `DiscomController`, `ElectricityConnectionController`, `DiscomRequestController`
- `modules/workflow/entity/WorkflowHistory.java`, `modules/workflow/repository/WorkflowHistoryRepository.java`
- `integration/discom/`: `DiscomAdapter`, `ManualDiscomAdapter`, `DiscomAdapterRegistry`
- `backend/src/test/java/com/orelse/evmobility/DiscomModuleTests.java`

(Java paths are under `backend/src/main/java/com/orelse/evmobility/`.)

### Modified: backend
- `modules/auth/service/RoleGrantPolicy.java`: delegation rules (§1a).
- `modules/auth/controller/RoleController.java`: `GET /roles/assignable`.
- `exception/GlobalExceptionHandler.java`: 400 for malformed input, 409 for optimistic-lock conflicts.
- `src/test/.../Phase2VerificationTests.java`: the VER-03 tests are now active (8 new grant tests).
- `src/test/.../migration/FlywayPostgresMigrationTest.java`: expects V14; new V12 → V14 upgrade test; Phase 3 schema and trigger checks.

`NoDiscomRegionScopeProvider` (Phase 2) is left in place. The new DB-backed provider is `@Primary`.

### Created: frontend
- `frontend/src/api/discomApi.ts`
- `frontend/src/components/discom/DiscomUi.tsx`
- `frontend/src/pages/DiscomsPage.tsx`, `ElectricityConnectionsPage.tsx`, `DiscomRequestsPage.tsx`

### Modified: frontend
- `App.tsx`: three routes, each behind `ProtectedRoute` with the backend permissions.
- `components/layout/Sidebar.tsx`: three items, shown only to holders of those permissions.
- `components/common/StatusBadge.tsx`: colours for the new statuses.
- `components/common/Modal.tsx`: scrollable body (§1c).
- `api/axiosClient.ts`: field-level validation messages.
- `api/iamApi.ts`, `pages/UserManagementPage.tsx`: the role list comes from `/roles/assignable`.

### Docs
- Created: this report.
- Updated: `PHASE_STATUS.md`, `IMPLEMENTATION_DECISIONS.md` (#21–#30), `DATABASE_MIGRATIONS.md`, `ROLE_PERMISSIONS.md`.

---

## 3. Database migrations

| Version | Effect | Type |
|---|---|---|
| **V13** `role_assignment_delegation` | Adds permission `ROLE_ASSIGN_DELEGATED` (granted to SUPER_ADMIN and ORGANIZATION_ADMIN). Creates `role_assignment_rules` (FKs to `roles`, unique pair, no self-rule) and seeds 5 Organization Admin rules. | Additive. All inserts use `ON CONFLICT DO NOTHING`. |
| **V14** `discom_module` | 13 new tables: `discoms`, `discom_regions`, `discom_region_pincodes`, `discom_officers`, `discom_officer_regions`, `discom_config_codes`, `discom_integration_configs`, `electricity_connections`, `utility_meters`, `utility_meter_readings`, `discom_tariff_profiles`, `discom_requests`, `workflow_history`. Also adds the append-only trigger on `workflow_history`. CHECK constraints cover codes, PIN codes, credential names, statuses, positive loads, voltage, phase, date order and non-negative readings. **No DISCOM data is seeded.** | Additive. No existing table or column is changed. |

**Applied to the dev database** (`orelse_ev_mobility`) by a normal application start with `validate-on-migrate: true`. The log line was `Successfully validated 14 migrations … now at version v14`.
- **Backup first:** `D:\orelse\db_backups\orelse_ev_mobility_pre_v13_v14_20261214.dump` (`pg_dump -Fc`, 125 KB, 28 table-data entries listed by `pg_restore -l`).
- **Before/after comparison:** row counts and MD5 hashes were compared for users (id, email, password hash, organization), user_roles, organizations and sites. Counts were compared for chargers, charging_sessions, audit_logs and role_permissions. **Everything is identical except `role_permissions` 273 → 275**, which is the two expected V13 grants.
- **Recovery:** V13 and V14 only add objects, so the app keeps working if they are left in place. For a full rollback, restore the backup above into a fresh database. Do not hand-edit the Flyway history.

---

## 4. APIs added or changed (all under `/api/v1`, all JWT-authenticated)

| Method & path | Permission (`@PreAuthorize`) | Resource rule in the service |
|---|---|---|
| `GET /roles/assignable` | USER_CREATE or USER_ACCESS_ASSIGN | `RoleGrantPolicy.canGrant` per role |
| `GET /discoms`, `GET /discoms/{id}`, `GET /discoms/{id}/regions`, `…/regions/{r}/pincodes`, `GET /discoms/{id}/config-codes` | DISCOM_VIEW or DISCOM_REQUEST_CREATE or ELEC_CONNECTION_VIEW | Officers: only their DISCOMs (others return 404). Others: active DISCOMs. |
| `POST/PUT /discoms`, `POST/PUT …/regions`, `POST/DELETE …/pincodes`, `POST/PUT …/officers`, `POST/PUT …/config-codes`, `PUT …/integration` | DISCOM_MANAGE | Platform-level (SUPER_ADMIN) |
| `GET /discoms/{id}/officers` | DISCOM_VIEW | SUPER_ADMIN, AUDITOR, CPO_ADMIN, or officers of that DISCOM |
| `GET /discoms/{id}/integration`, `GET …/tariff-profiles` | DISCOM_VIEW | Officers: own DISCOM |
| `POST …/tariff-profiles`, `POST …/tariff-profiles/{t}/close` | DISCOM_TARIFF_MANAGE | Officer of **that** DISCOM, or SUPER_ADMIN |
| `GET /electricity-connections`, `GET /electricity-connections/{id}` | ELEC_CONNECTION_VIEW | Filtered by organization, assigned sites or officer regions (out of scope returns 404) |
| `POST/PUT /electricity-connections[/{id}]` | ELEC_CONNECTION_MANAGE | Own organization only; site-scoped users only their assigned sites; officers cannot write |
| `GET …/{id}/meters`, `GET …/{id}/consumption`, `GET /utility-meters/{m}/readings` | UTILITY_METER_VIEW | Same as connection read |
| `POST …/{id}/meters`, `PUT /utility-meters/{m}`, `POST /utility-meters/{m}/readings`, `POST …/readings/import` | UTILITY_METER_MANAGE | Tenant write scope, or an officer whose region covers the connection |
| `GET /discom-requests`, `GET /discom-requests/{id}` | DISCOM_REQUEST_CREATE, DISCOM_REQUEST_DECIDE or DISCOM_VIEW | Scope filter (organization, sites, regions) |
| `POST /discom-requests` | DISCOM_REQUEST_CREATE | Own organization; the site and connection must belong to it; site-scoped users only their sites |
| `POST /discom-requests/{id}/actions` | DISCOM_REQUEST_CREATE or DISCOM_REQUEST_DECIDE | Side and state rules in §1b. The response lists the allowed actions. |

**Errors use the existing `ErrorResponse` shape:**
- 400: validation (with field errors), malformed input, invalid transition.
- 403: missing permission, or a write outside scope.
- 404: unknown ID **or out-of-scope read** (V3 §9.3, so existence isn't leaked).
- 409: duplicate, overlap, closed record, or concurrent edit.

---

## 5. Role and permission changes
- **New permission:** `ROLE_ASSIGN_DELEGATED`, held by SUPER_ADMIN and ORGANIZATION_ADMIN.
- **No other role-permission links changed.** The DISCOM permissions already existed from V10 and are now enforced by real endpoints.
- **Organization Admin** can now assign SITE_MANAGER, EV_OPERATOR, FLEET_MANAGER, FINANCE_VIEWER and AUDITOR in its own organization. Its own permission set is unchanged (tested through `/auth/me`).
- **DISCOM_OFFICER** scope is now real: its assigned regions and their descendants (`DbDiscomRegionScopeProvider`). The Phase 2 "deny everything" placeholder is no longer used.
- See `ROLE_PERMISSIONS.md` for the updated grant rules.

---

## 6. Tests executed (actual results)

Commands:
- `mvn -o test`, with `MIGRATION_TEST_PG_URL`, `MIGRATION_TEST_PG_USER`, `MIGRATION_TEST_PG_PASSWORD` and `MIGRATION_TEST_VALIDATE_DB=orelse_ev_mobility` set. Credentials were read from the dev profile and never printed.
- `npx tsc --noEmit`
- `npm run build`

| Suite | Run | Passed | Failed | Skipped |
|---|---|---|---|---|
| DiscomModuleTests (new) | 14 | 14 | 0 | 0 |
| Phase2VerificationTests (8 new VER-03 tests) | 20 | 20 | 0 | 0 |
| Phase2SecurityTests | 18 | 18 | 0 | 0 |
| EnterpriseRbacSecurityTests | 8 | 8 | 0 | 0 |
| NotificationCenterTests | 4 | 4 | 0 | 0 |
| FlywayPostgresMigrationTest (**PostgreSQL 16**) | 4 | 4 | 0 | 0 |
| OrelseEvMobilityApplicationTests | 1 | 1 | 0 | 0 |
| **Total** | **69** | **69** | **0** | **0** |

**What `DiscomModuleTests` covers.** It runs through MockMvc with real logins, using two organizations and two DISCOMs from different states with different code sets.
- Master data: only SUPER_ADMIN may manage it; validation; duplicates.
- Region hierarchy: level order, cross-DISCOM parent, self-cycle.
- PIN code validation.
- Officers see only their own DISCOM.
- Codes are per DISCOM, so no code change is needed to add another state's DISCOM (V3 acceptance criterion).
- **Connection read isolation, checked for 11 actors × 3 connections on both list and get:** SUPER_ADMIN, two Organization Admins, CPO, Auditor, site-scoped Site Manager and EV Operator, a circle officer, a zone officer (descendants), an officer of another DISCOM, an officer with no assignment. HOST, DRIVER and FINANCE_VIEWER get 403.
- Cross-org and out-of-scope writes are denied, and the data is unchanged afterwards.
- Connection status transitions.
- Meter and reading rules: monotonic register, future time, before installation, duplicate, officer region write, cross-org 404, Auditor 403.
- Consumption arithmetic.
- CSV all-or-nothing.
- Tariff ownership, overlap (including open-ended), foreign category and non-object components.
- The full request workflow, including wrong side, wrong state, wrong region and missing comment; 8 history rows; audit entries; approval does not change the load; out-of-scope reads return 404.
- Site Manager requests are limited to assigned sites.
- Integration adapter: only MANUAL; a credential value is rejected.
- A reflection check that **every DISCOM endpoint has `@PreAuthorize`**.

**What the PostgreSQL migration tests cover.**
- Fresh V1 → V14 with validation on.
- V9 → V14 upgrade: users, organizations and role links preserved; 5 migrations run.
- New **V12 → V14 upgrade**: users, password hashes, role links, organization links and role permissions all unchanged; no existing column altered.
- V13 grants and rules are exactly as specified.
- All 14 new tables exist, with no DISCOM data seeded.
- DB CHECKs reject a bad DISCOM code and a secret-like credential reference.
- `workflow_history` UPDATE and DELETE are blocked by the trigger.
- Dev database validation (`[VER-01] successful=true`). The schema-drift report is unchanged from Phase 2: the same two pre-existing Hibernate-named unique constraints, and nothing new.

**Frontend:** `tsc --noEmit` reports no errors. `npm run build` succeeds. Its 907 kB chunk-size warning was already there before this phase.

---

## 7. Browser verification (in-app browser, local dev servers, seeded dev accounts)

| Check | Result |
|---|---|
| Organization Admin, narrow viewport | DISCOMs page with the manual-process notice and the empty state; no "Add DISCOM" button (it lacks DISCOM_MANAGE). |
| Super Admin, create DISCOM | An invalid code shows the field-level error (after the fix in §1c). A valid code saves, shows the success message and the list refreshes. |
| Mobile modal | Before the fix, Save was unreachable. After the fix the body scrolls and Save works. |
| Detail: regions | Adding a region works; the success state and hierarchy table show. |
| Detail: codes and integration (light theme, 1366 px) | Codes grouped by type; MANUAL adapter with all capabilities "no"; credential-name hint; no open errors. |
| Electricity connection detail (mobile width) | Meter, readings and consumption all load. **Consumption calculation:** 900 kWh = (1450 − 1000) × MF 2. |
| Decreasing reading | Rejected with a clear message. |
| Request workflow | Super Admin submits with a DISCOM reference; status, history timeline and next actions update. |
| Light theme contrast | The info alert was changed from the non-themed `sky` palette to the themed `cyan` (text rgb(14,116,144) on a light tint). |
| Isolation on the live dev DB | The HQ Organization Admin and Site Manager see 0 of the other organization's connections and requests. Finance Viewer gets 403 on all DISCOM APIs. Organization Admin's `/roles/assignable` returns exactly the 6 expected roles. |
| User Management | The role picker shows the backend list (all 11 roles for Super Admin). The dialog was closed without saving. |
| Regression | Dashboard, Sites, Chargers, Sessions and Users pages all loaded. The console showed no errors from these loads; the errors listed came from earlier page loads, such as old hot-reload attempts and my own expected 400/403 probes. |

**Not checked in the browser:** a real DISCOM officer sign-in, because no officer account is seeded. Officer scope is covered by the backend tests only. Not every pre-existing page was opened in light theme in this phase.

**Test data left in the dev database by this verification:**
- DISCOM `ZZ-UITEST` ("UI Test DISCOM (Phase 3 verification)") with region `Z1` and 4 codes.
- Connection `UITEST-0001`, belonging to "Metro E-Mobility Partner Corp" at site "Ghadage Patil Industry".
- Meter `UITEST-M1` with 2 readings.
- One request, status SUBMITTED, with reference `PORTAL-TEST-123`.
- Matching audit and history rows.

There is no delete API, by design. These records can be removed with SQL if you want; that needs your approval because `workflow_history` and `audit_logs` are append-only.

---

## 8. Known issues and limitations
- **No electricity documents or uploads** (D11). The `DOCUMENT_TYPE` code type exists, but nothing can be uploaded yet.
- **Only the MANUAL adapter.** Request submission, status and readings are entered by people. The UI says so on every screen.
- **Officers are assigned by user ID** (a UUID text field). There is no user picker yet.
- **Tariff profiles** are stored as published JSON. No cost calculation uses them yet; that is reporting work in Phase 7.
- **Per-DISCOM workflow overrides are not supported.** All DISCOMs use the V3 standard request workflow.
- **Info requests** are recorded as comments in the history; there is no separate checklist table.
- **The overlap check runs in the service** under a row lock, not as a DB exclusion constraint (needs `btree_gist`, D8).
- **Puppet-account residual risk** for delegated roles (§1a, D-P3-3).
- **Pre-existing, unchanged:** the VER-02 constraint-name drift on the dev DB, the bundle-size warning, and the HIGH config risks from Phase 2 (unset profile, unsigned webhooks).

## 9. External integration dependencies
| Dependency | State | What unblocks it |
|---|---|---|
| DISCOM APIs or portals (any state) | **Not available. Not assumed. Not simulated.** | An official interface specification, credentials and written authorization per DISCOM. Then add a `DiscomAdapter` implementation and allow its type in the registry. No business code changes are needed. |
| Document exchange with DISCOMs | Not available | D11 storage decision, then a DOCUMENT adapter |
| CMS / Finance | Not touched in this phase | D1 / D3 (unchanged) |

## 10. How to run
```powershell
cd D:\orelse\EV_MOBILITY\backend; $env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"; mvn spring-boot:run
```
```powershell
cd D:\orelse\EV_MOBILITY\frontend; npm run dev
```
The dev profile needs no extra settings. On first start against a V12 database, Flyway applies V13 and V14 (validation on). Back up first if the database holds data you care about.

**Tests:**
```powershell
cd D:\orelse\EV_MOBILITY\backend; mvn test
```
For the PostgreSQL migration tests, also set `MIGRATION_TEST_PG_URL`, `MIGRATION_TEST_PG_USER` and `MIGRATION_TEST_PG_PASSWORD`. Set `MIGRATION_TEST_VALIDATE_DB` as well if you want the dev-database report.

**New screens in the sidebar:** DISCOMs, Electricity Connections, DISCOM Requests. Each is visible only to holders of its permissions.

## 11. Existing functionality and data
- **Existing tests:** Phase 2 had 48 backend tests. 2 VER-03 placeholders were replaced by 8 real tests, and the other 46 still pass. In addition, 14 DISCOM tests and 1 new PostgreSQL upgrade test pass, for 69 in total.
- **Existing pages:** dashboard, sites, chargers, sessions and users load. Light, dark and system themes are unchanged; the theme was switched back to dark afterwards.
- **Dev data:** unchanged except the 2 V13 grants (§3). Existing users, passwords, role links, organizations, sites, chargers and sessions are untouched.
- **Migrations:** V1–V12 are unmodified, and Flyway validation is on.
- **Not done:** no `flyway repair`, no git, no credential rotation.

## 12. Decisions needing your approval
| # | Decision | Recommendation |
|---|---|---|
| D-P3-1 | **Document storage (V3 D11)** for electricity documents and, later, Host documents | Approve the StoragePort with a local private-disk adapter for dev and object storage for production, before Phase 4 (Host needs it). |
| D-P3-2 | **`btree_gist` extension (V3 D8)** for a DB-level no-overlap constraint on tariff profiles | Optional. The current service-level lock is sufficient for manual entry volumes. |
| D-P3-3 | **Invite-based onboarding** instead of an admin-set initial password (closes the delegated-role residual risk) | Do it before Phase 4 attaches endpoints to `HOST_MILESTONE_MANAGE` and `HOST_APPLICATION_VIEW`. |
| D-P3-4 | **Remove the Phase 3 UI test data** listed in §7 from the dev DB | Optional; it is harmless and useful for review. |
| D-P3-5 | **Seed a DISCOM officer test account** for browser checks (dev only, not in a migration) | Approve if you want officer-side browser verification. |
| — | Drop the `orelse_backup_verify` database from the Phase 2 remediation | Still pending from Phase 2. |

---

## Addendum: Phase 3 closure (2026-12-14)
Your decisions on §12 were carried out as follows. Details are in `docs/PHASE4_READINESS_REPORT.md`.

| # | Your decision | Outcome |
|---|---|---|
| D-P3-1 | Approve a provider-independent storage architecture | Designed in `docs/DOCUMENT_STORAGE_DESIGN.md`; not implemented; no paid provider |
| D-P3-2 | Defer `btree_gist` | Deferred; the service-level overlap check stays |
| D-P3-3 | Invitation-based activation before Phase 4 | **Implemented** (V15). Non-Super-Admins can no longer set other users' passwords, so the puppet-account risk in §1a is closed. |
| D-P3-4 | Keep the UI test records | Kept. Exact IDs, foreign-key dependencies and a cleanup procedure are documented (readiness report §4). Task C added regions UT-C1/UT-C2 and connections UITEST-0002/0003 to the same test DISCOM. |
| D-P3-5 | Dev-only DISCOM officer account | Created through the APIs (not a migration) by `scripts/dev/create_dev_discom_officer.py`. Restricted to UT-C1. 16/16 checks pass, including cross-region and cross-organization denials. Its password is stored only outside the project. |

**Updated test totals:** 79 run, 79 passed (adds 10 `InvitationSecurityTests`; the migration tests now cover V15).
