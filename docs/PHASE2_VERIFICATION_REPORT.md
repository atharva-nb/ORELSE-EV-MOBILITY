# Phase 2 — Final Security and Database Verification Report

Date: 2026-12-14 · Scope: Phase 2 only · Reference: `docs/ORELSE_TECHNICAL_DESIGN_V3.md`

Legend: **[TEST]** result of an executed test · **[INSPECT]** code/config inspection · **[ASSUME]** not verifiable here.

## 1. Executive verdict

**PASS WITH LIMITATIONS.** No CRITICAL issue was found. The verification uncovered three issues: one in the database migration history, one in the role-grant rules, and one in legacy-token handling. The legacy-token issue (VER-04) was fixed during verification. The other two are open and need your decisions:

- **VER-01 (HIGH):** normal Flyway validation **fails** on the dev database because of a V6 checksum mismatch. The migration system is therefore **not fully healthy**.
- **VER-03 (HIGH):** under the V10 permission matrix, ORGANIZATION_ADMIN **cannot** grant SITE_MANAGER or AUDITOR. The cause is that those roles were given new Host permissions that ORGANIZATION_ADMIN itself does not hold.

## 2. Flyway V6 checksum investigation (VER-01, HIGH, pre-existing)

| | Value |
|---|---|
| Checksum recorded in `orelse_ev_mobility` | 24112815 |
| Checksum of current `V6__…sql` file | 1970994026 |
| V6 `installed_on` | 2026-11-25 16:23:48 |
| V6 file last modified | 2026-11-25 16:24:57 (69 s later) |

- **Cause [INSPECT]:** the file was edited after it had been applied. What changed cannot be reconstructed, because there is no git history and no copy of the original. The dev database contains two V6-style rows that are not in the current file (session `SES-20261124-0001` and finance ref `INV-FIN-20261124-884`). These may come from the original V6 or from later use of the app; I could not tell which.
- **Validation with Flyway's normal settings [TEST]:** `existingDatabaseValidationAndSchemaDriftReport` reports `successful=false`. The only problem is `V6 CHECKSUM_MISMATCH`. Every other version (V1–V5, V7–V12) matches.
- **A fresh database [TEST]:** a database built from V1–V12 with validation ON migrates and validates cleanly.
- **Environments:**
  - Only the local databases could be checked. `orelse_ev_mobility` has the mismatch. My test copies were rebuilt from scratch and do not.
  - Staging and production could not be checked from this machine [ASSUME]. Any database that ran the *original* V6 will show the same mismatch.
- **Concealment:**
  - V10–V12 do not touch V6 [INSPECT].
  - The application starts only because `spring.flyway.validate-on-migrate: false` was **already** set in `application.yml` before Phase 2. I left it unchanged; turning validation on today would stop dev startup.
  - My Phase 2 upgrade test also turned validation off. **I removed that.** It now upgrades V9→V12 with validation ON, and a separate read-only test reports the V6 mismatch openly.
- **Schema drift [TEST]:**
  - Columns are identical to a fresh V1–V12 build.
  - Constraint *definitions* are identical.
  - Two extra **duplicate** unique constraints exist only in dev, both created by Hibernate under the old `ddl-auto: update`: `connectors.uk3duib9j0v45ri65sdcchoop1o` and `fleet_drivers.uk7gtib1vgtgt81bol2opi4oblm`. They duplicate `uq_charger_connector` and `uq_fleet_driver_user`. Harmless; LOW.

**Recovery options** (none were applied). Every option except (d) needs your explicit approval:
- **(a) Recommended:** confirm the dev data is acceptable, then run `flyway repair` on the dev database only. Repair records the current V6 checksum, after which `validate-on-migrate` can be switched back on.
- **(b)** Restore the original V6 file content, if a copy exists anywhere (another machine, a backup, a teammate). This is the best option for any shared or production database that ran the original V6.
- **(c)** Rebuild the dev database from V1–V12. This deletes dev data.
- **(d)** Status quo: keep validation off. Not recommended, because it also hides future edits to migration files.

## 3. Secrets and configuration audit

Only file and variable names are listed here, never values.

| Item | Finding | Severity |
|---|---|---|
| `application.yml` | `JWT_SECRET`, `CMS_API_KEY`, `CMS_WEBHOOK_SECRET`, `FINANCE_API_KEY`, `FINANCE_WEBHOOK_SECRET` have no default values; no literals remain [INSPECT] | OK |
| `application-prod.yml` | `SPRING_DATASOURCE_URL/USERNAME/PASSWORD` are required, with no defaults [INSPECT] | OK |
| Production without `JWT_SECRET` | Exits with code 1: "app.jwt.secret is not configured" [TEST] | OK |
| `application-dev.yml` `JWT_SECRET` fallback | This is the previously committed key, and it has no "dev-only" marker in the value. I kept it so existing dev sessions stay valid; rotating it needs your approval | MEDIUM |
| `application-dev.yml` `SPRING_DATASOURCE_*` fallbacks | Local default credentials | LOW |
| `application-dev.yml` CMS/Finance fallbacks | Values are visibly mock/test values | LOW |
| `application-test.yml` | Test-only literal JWT secret and H2 credentials | LOW |
| `backend/.env.example`, `frontend/.env.example` | Placeholders only | OK |
| Default profile | `SPRING_PROFILES_ACTIVE` defaults to `dev` (already the case before Phase 2). A deployment that forgets to set it runs with the dev fallback secrets | HIGH (pre-existing) |
| Postman collection | Contains the dev seed password only; no tokens | LOW |

**Effect on existing sessions:** the secret's value did not change, so access tokens from before Phase 2 still verify. Old refresh tokens are handled under the legacy policy described in §6.

## 4. Role and permission audit

- **Roles [TEST]:** all 11 roles exist after V10 on PostgreSQL (`assertRoleMatrix`).
- **Permission counts:** SUPER_ADMIN 68 (all), ORGANIZATION_ADMIN 50, CPO_ADMIN 48, SITE_MANAGER 24, EV_OPERATOR 15, FLEET_MANAGER 18, FINANCE_VIEWER 5, AUDITOR 23, HOST 6, DISCOM_OFFICER 9, DRIVER 7.
- **Test matrix:** `Phase2VerificationTests` loads the *exact* matrix from the database.
- **Endpoint coverage [INSPECT]:**
  - 102 endpoints were inventoried. Every non-auth endpoint has `@PreAuthorize`.
  - Unauthenticated by design: login, refresh and logout.
  - Public with no signature check: the CMS and Finance webhooks (**HIGH, pre-existing, planned for Phase 6**).
- **FINANCE_VIEWER and AUDITOR [TEST]:**
  - 0 of 58 write attempts succeeded.
  - Most returned 403. Some POST/PUT requests with empty bodies returned 400, because request validation runs before the permission check. No data was changed either way.

## 5. Resource authorization (IDOR) audit

Method: every by-id and list endpoint was called with records from another organization, an unassigned site or fleet, or another driver. A request counts as a leak if it returns 2xx with that foreign record in the body. A positive control (SUPER_ADMIN must see the foreign data) proves the probe can detect a leak.

| Scope | Result | Status |
|---|---|---|
| Organization isolation (ORGANIZATION_ADMIN, CPO_ADMIN, AUDITOR, FINANCE_VIEWER; 21 list + 26 by-id endpoints) | 0 leaks [TEST] | Verified and working |
| Site assignment (SITE_MANAGER, EV_OPERATOR on unassigned site in the same organization) | 0 leaks [TEST] | Verified and working |
| Fleet assignment (FLEET_MANAGER) | 0 leaks [TEST] | Verified and working |
| Driver isolation (other driver's session, energy, live data, meter readings, finance, notifications; stop and unlock) | 0 leaks; 0 accepted writes [TEST] | Verified and working |
| ORGANIZATION_ADMIN writes to another organization (sites, chargers, connector status, sessions, refund, fleets, vehicles, notifications) | 0 accepted [TEST] | Verified and working |
| HOST and DISCOM_OFFICER, with or without an organization: operational data | 0 leaks [TEST] | Verified and working |
| Host property ownership | No property endpoints exist yet; `assertOwnedByCurrentUser` is ready | Depends on Phase 4 |
| DISCOM region restriction | No DISCOM endpoints exist yet; `NoDiscomRegionScopeProvider` denies everything (fail-closed) | Depends on Phase 3 |
| Audit-log list | Scoped to the caller's own organization. Records of the caller's own denied attempts name the probed ids; that is expected | Verified and working |

**Known carry-overs, not leaks:** within its own scope, `PATCH /connectors/{id}/status` still allows a manual status overwrite, and `POST /finance/{id}/refund` still exists. Both are due for removal in Phase 6, per V3.

## 6. JWT and refresh-token audit

| # | Check | Result |
|---|---|---|
| 1 | Refresh token used as access token → 401 | [TEST] Phase2SecurityTests |
| 2 | Access token used as refresh token → 400 | [TEST] new test + live call |
| 3 | Expired and tampered tokens rejected | [TEST] Phase2SecurityTests |
| 4 | Rotation issues a new pair and revokes the old one | [TEST] + live call |
| 5 | Reusing an old refresh token → 400, and **every** token of that user is revoked | [TEST] + live call (old=400, new token in the same family=400) |
| 6 | Logout revokes the refresh token | [TEST] |
| 7 | Deactivating an account revokes its refresh tokens; refresh then returns 403 | [TEST] |
| 8 | Legacy tokens from before Phase 2 (no `typ`, no `jti`) | [TEST] see VER-04 below |
| 9 | No raw token in `refresh_tokens` or `audit_logs` | [TEST] only the 36-character jti or a 63-character `legacy-` SHA-256 fingerprint is stored; audit rows were checked for the token strings |

**VER-04 (MEDIUM, fixed during verification):**
- **Problem:** a legacy refresh token (no jti) could be used again and again until it expired (7 days). Logout could not revoke it either.
- **Fix:** in `RefreshTokenService`, after a legacy token's first use or logout, its SHA-256 fingerprint is recorded as revoked. Presenting it again is treated as reuse and revokes that user's whole family.
- **Tests:** `legacyRefreshTokenIsSingleUseAndRawTokensAreNeverStored` and `logoutRevokesALegacyRefreshToken`.
- **Remaining risk (LOW):** a *stolen* legacy token that the real user has not yet used still works once, until it expires.

## 7. User-management authorization audit

| Check | Result |
|---|---|
| Users cannot change their own roles, organization, access or status | [TEST] Phase2SecurityTests |
| ORGANIZATION_ADMIN cannot grant SUPER_ADMIN | [TEST] 403 |
| A role can only be granted if all its permissions are held by the granting admin | [TEST] |
| Changes to users in another organization; moving a user to another organization | [TEST] refused; the organization stays unchanged |
| The frontend role picker uses the same rule as the backend | [INSPECT] + live `/roles` vs. `/auth/me` comparison |
| **VER-03 (HIGH)** ORGANIZATION_ADMIN grants under the real V10 matrix | [TEST] grants OA, EV_OPERATOR, FLEET_MANAGER, FINANCE_VIEWER; **refuses SITE_MANAGER** (missing `HOST_MILESTONE_MANAGE`) and **AUDITOR** (missing `HOST_APPLICATION_VIEW`). This is a functional regression: before V10, ORGANIZATION_ADMIN could assign SITE_MANAGER. The test describing the intended behaviour is present but `@Disabled` until you decide on the fix |

**Proposed fix for VER-03 (needs your approval):** an additive migration, V13, that grants ORGANIZATION_ADMIN the 6 Host-workflow permissions CPO_ADMIN already has (`HOST_APPLICATION_VIEW`, `HOST_APPLICATION_REVIEW`, `HOST_MILESTONE_MANAGE`, `DOCUMENT_VERIFY`, `CMS_REGISTRATION_MANAGE`, `SITE_ACTIVATE`). The alternative is to remove `HOST_MILESTONE_MANAGE` from SITE_MANAGER and `HOST_APPLICATION_VIEW` from AUDITOR; that would narrow V3.

## 8. Audit-log verification

- **Events recorded [TEST]:** `LOGIN_SUCCESS`, `LOGIN_FAILURE`, `LOGOUT`, `USER_STATUS_CHANGED` (deactivation), `USER_ROLES_CHANGED`, `USER_ACCESS_ASSIGNED` (roles, site and organization before and after), `TOKEN_REFRESH_REJECTED` and `AUTHORIZATION_DENIED`.
- **No secrets [TEST]:** audit rows contain no passwords or tokens. Login failure records the email only.
- **Database protection active [TEST]:**
  - On PostgreSQL, trigger `trg_audit_logs_append_only` is enabled on `orelse_ev_mobility`.
  - `UPDATE` and `DELETE` are rejected on a fresh build and on the V9→V12 upgrade (`assertAuditLogIsAppendOnly`).
- **Limits [ASSUME]:** the database owner can still disable the trigger. A separate, restricted application database role is recommended (LOW).

## 9. PostgreSQL migration and regression results

**Full suite** (JDK 21, PostgreSQL 16.16 local):
```
MIGRATION_TEST_PG_URL=jdbc:postgresql://localhost:5432/ MIGRATION_TEST_VALIDATE_DB=orelse_ev_mobility \
MIGRATION_TEST_PG_USER=… MIGRATION_TEST_PG_PASSWORD=… mvn -o test
```

| Test class | Run | Pass | Fail | Skip | Database |
|---|---|---|---|---|---|
| EnterpriseRbacSecurityTests | 8 | 8 | 0 | 0 | H2 |
| NotificationCenterTests | 4 | 4 | 0 | 0 | H2 |
| OrelseEvMobilityApplicationTests | 1 | 1 | 0 | 0 | H2 |
| Phase2SecurityTests | 18 | 18 | 0 | 0 | H2 |
| Phase2VerificationTests | 14 | 13 | 0 | 1 (VER-03, intentionally disabled) | H2 |
| FlywayPostgresMigrationTest | 3 | 3 | 0 | 0 | **PostgreSQL** |
| **Total** | **48** | **47** | **0** | **1** | |

**PostgreSQL migration tests [TEST]:**
- A fresh V1→V12 build with validation ON passes.
- Upgrading V9→V12 with validation ON preserves every user id, email, password hash, organization link, role link and site-access row; a second run executes 0 migrations; validation then passes.
- The read-only dev database report shows the V6 mismatch only. Columns and constraint definitions match a fresh build.

**Live regression on the dev database, backend restarted at schema version 12 [TEST]:**
- 17 B2B list endpoints and 4 by-id endpoints return 200 for SUPER_ADMIN.
- The 8 seeded users can log in and `/auth/me` returns 200 for each.
- Role differences are as designed:
  - FINANCE_VIEWER gets 403 on sites and sessions.
  - DRIVER gets 403 on the dashboard and sites, and 200 on its own sessions.

**Theme [TEST, browser]:** dark theme body colour `rgb(15,23,42)` (unchanged); light theme body `rgb(255,255,255)`.

## 10. Files modified during this verification

- **Created:**
  - `backend/src/test/java/com/orelse/evmobility/Phase2VerificationTests.java`
  - `docs/PHASE2_VERIFICATION_REPORT.md`
- **Modified:**
  - `backend/src/main/java/com/orelse/evmobility/modules/auth/service/RefreshTokenService.java` (VER-04 fix)
  - `backend/src/test/java/com/orelse/evmobility/migration/FlywayPostgresMigrationTest.java` (validation no longer turned off; V9→V12 upgrade test; read-only drift report)
  - `docs/PHASE_STATUS.md`, `docs/DATABASE_MIGRATIONS.md`
- **Not touched:** migrations V1–V12, Flyway history, configuration files, credentials.
- **Test databases:** `orelse_migration_test` and `orelse_upgrade_test` were dropped and rebuilt by the tests. They are test-only.

## 11. Remaining limitations

| ID | Issue | Severity |
|---|---|---|
| VER-01 | V6 checksum mismatch on dev; validation disabled since before Phase 2 | HIGH |
| VER-03 | ORGANIZATION_ADMIN cannot assign SITE_MANAGER or AUDITOR | HIGH |
| CFG-1 | Default profile is `dev` | HIGH (pre-existing) |
| WH-1 | Unsigned public CMS and Finance webhooks | HIGH (pre-existing, Phase 6) |
| CFG-2 | Dev JWT fallback is the previously committed key | MEDIUM |
| CO-1 | Manual connector-status endpoint and refund endpoint still exist | MEDIUM (Phase 6) |
| VER-04r | A stolen, not-yet-used legacy refresh token works once, until it expires (≤ 7 days) | LOW |
| VER-02 | Two duplicate Hibernate-created unique constraints in dev | LOW |
| AUD-1 | Database owner can disable the audit trigger | LOW |
| H/D | Host property and DISCOM region checks not exercised on endpoints yet | Depends on Phases 3–4 |

## 12. Running the verified application

```powershell
cd D:\orelse\EV_MOBILITY\backend; $env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"; mvn spring-boot:run
```
```powershell
cd D:\orelse\EV_MOBILITY\frontend; npm run dev
```
- Development needs no environment variables.
- **Production:** set `SPRING_PROFILES_ACTIVE=prod` and the variables listed in `backend/.env.example`.
- **PostgreSQL tests:** also set `MIGRATION_TEST_PG_URL`, `MIGRATION_TEST_PG_USER` and `MIGRATION_TEST_PG_PASSWORD`, plus `MIGRATION_TEST_VALIDATE_DB` if you want the dev database report.

## 13. Phase 2 readiness recommendation

Phase 2 can be approved **once VER-03 is decided**. VER-03 is a real functional regression for organization administrators. VER-01 should be resolved before any shared or production deployment, but it does not block Phase 3 development. Recommended decisions:
1. Approve V13, which grants ORGANIZATION_ADMIN the Host-workflow permissions (fixes VER-03).
2. Approve `flyway repair` on the **dev** database only, then switch `validate-on-migrate` back on (fixes VER-01 locally). Option (b) applies if the original V6 file can be found.
3. Approve changing the default profile so a missing `SPRING_PROFILES_ACTIVE` fails safely, and rotating the dev JWT fallback (invalidates current dev sessions).

---

# Addendum — Controlled Phase 2 remediation (2026-12-14)

## A. VER-01: V6 checksum repair on the development database

### Safeguards, completed before any repair

1. **Backup**
   - **Command:** `pg_dump -Fc` (PostgreSQL 16 client) of `orelse_ev_mobility`, taken with the backend stopped (0 open connections).
   - **File:** `D:\orelse\db_backups\orelse_ev_mobility_pre_v6_repair_20261214.dump`. It is outside the project folder and contains dev data, including password hashes.
   - **Size and hash:** 123,578 bytes, SHA-256 `a9731246b84c90f30604e9892cbd010b788a2c4d319bb94baedf03ede07b9800`.
   - **Restore test:** `pg_restore --exit-on-error` into a new database `orelse_backup_verify` exited with 0.
   - **Comparison with the source** (per table: row count and an MD5 over every row):
     - All 27 tables (644 rows) are identical, and so are the 12 Flyway history rows, the columns, indexes and triggers.
     - One cosmetic difference: PostgreSQL rewrites the text of the two V10 CHECK constraints (`chk_organizations_org_type`, `chk_users_user_type`) into an equivalent form on restore. Both databases reject an invalid value and accept a valid one identically; the test updates were rolled back.
   - **Result:** the backup is usable.
2. **Checksums before repair:** the database recorded **24112815**; the current `V6__seed_operational_sessions_and_telemetry.sql` file gives **1970994026** (file SHA-256 `603f1d73…63cca0`).
3. **What can and cannot be proven about the original V6:**
   - **Proven:** the file was changed after it was applied. It was applied at 16:23:48 and modified at 16:24:57 on 2026-11-25, so the checksums differ.
   - **Proven:** all rows the *current* file inserts are present in the database.
   - **Not provable:** what the original text was. There is no git history and no copy. Two rows that look like V6 seed data are in the database but not in the file (`SES-20261124-0001`, `INV-FIN-20261124-884`). They may come from the original V6 or from later use of the app.
   - **Consequence:** the repair accepts the *current* file as the record of V6. It does not certify that the original content matches it.
4. **Target identity:** `orelse_ev_mobility` on 127.0.0.1:5432, PostgreSQL 16.16, cluster system identifier 7712037513885262304. This is the local development cluster.
   - The repair tool refuses to run unless all four values match exactly.
   - No staging or production database is reachable from this machine.

### Repair
- **Tool:** `DevFlywayRepair` (scratchpad), which calls the Flyway 10.10.0 API, `Flyway.repair()`, against `orelse_ev_mobility` only. No SQL was run against `flyway_schema_history` by hand.
- **Validation before repair:** `successful=false`, invalid = `[V6: CHECKSUM_MISMATCH]`.
- **Repair output:** `aligned=[V6] removed=0 deleted=0 warnings=[]`.
- **Validation after repair:** `successful=true`, 0 invalid migrations.
- **Before/after comparison:** the only difference is the V6 history checksum (24112815 → 1970994026). Every table's row count and contents, the columns, constraints, indexes and triggers are unchanged.

### Validation turned back on
- **Change:** `application.yml`: `spring.flyway.validate-on-migrate: false` → `true`. This is the only configuration change.
- **Startup:** "Successfully validated 12 migrations"; schema version 12; "No migration necessary"; the app started in 7.6 s.
- **Logins:** all 9 seeded accounts log in (HTTP 200), and the main B2B endpoints return 200.

### Data integrity after startup, compared with the backup
- **Users:** 9 of 9 are identical in id, email, password hash, name, phone, role, status, created_at, organization, enabled flag and user_type. Only `last_login_at`, `updated_at` and `version` changed, because of my 9 smoke-test logins.
- **Audit log:** all 124 earlier rows are still present and byte-identical. 10 new `LOGIN_SUCCESS` rows came from the smoke test.
- **Refresh tokens:** all 27 earlier rows are unchanged; 10 are new.
- **Other data:** role links, organizations and all operational tables are identical.

### Which databases were repaired
| Database | V6 checksum now | Note |
|---|---|---|
| `orelse_ev_mobility` (dev) | 1970994026 | **repaired** |
| `orelse_backup_verify` | 24112815 | backup restore, untouched; can be dropped once you're satisfied |
| `orelse_migration_test`, `orelse_upgrade_test` | 1970994026 | rebuilt from the files by the tests; never repaired |
| `postgres` | — | no Flyway history |

**Tests after the repair:** `mvn -o test` with the PostgreSQL variables set ran 48 tests: 47 passed, 0 failed, 1 skipped (VER-03, disabled on purpose). The dev-database report now prints `successful=true []`, and the test now *requires* a clean validation.

**Restoring the backup if ever needed:**
```powershell
& "C:\Program Files\PostgreSQL\16\bin\pg_restore.exe" -h localhost -U <user> -d orelse_ev_mobility --clean --if-exists "D:\orelse\db_backups\orelse_ev_mobility_pre_v6_repair_20261214.dump"
```

**Other environments:** any staging or production database that ran the *original* V6 will fail validation once this `application.yml` is deployed there. For each such database, restore the original V6 file if it exists, or run a separate, reviewed repair. Do not deploy `validate-on-migrate: true` there before that.

## B. VER-03: Organization Admin role-grant regression (investigation only, not implemented)

### Why Site Manager and Auditor cannot be assigned
`RoleGrantPolicy.assertCanGrant` lets a non-Super Admin grant a role only if the granting admin holds **every** permission in that role. This rule blocks the "puppet account" escalation: an Organization Admin creates a user and sets their password, so any permission that user receives is in practice the Organization Admin's own. V10 gave two roles one Host-workflow permission each that Organization Admin does not hold:
- SITE_MANAGER holds `HOST_MILESTONE_MANAGE`.
- AUDITOR holds `HOST_APPLICATION_VIEW`.

### The six permissions proposed earlier (all held by CPO_ADMIN)
| Permission | What it allows | Needed for SM or AUDITOR? |
|---|---|---|
| `HOST_APPLICATION_VIEW` | Read host applications in scope | **yes (AUDITOR)** |
| `HOST_MILESTONE_MANAGE` | Update inspection, installation and onboarding milestones | **yes (SITE_MANAGER)** |
| `HOST_APPLICATION_REVIEW` | Record the ORELSE approval decision | no: an approval power |
| `DOCUMENT_VERIFY` | Accept or reject submitted documents | no: an approval power |
| `CMS_REGISTRATION_MANAGE` | Record charger registration in the CMS | no |
| `SITE_ACTIVATE` | Make a host site operational | no: the highest-impact step |

Granting all six would give Organization Admin approval and activation powers it doesn't need. **I'm withdrawing that proposal.**

### Recommended least-privilege fix: grant only the 2 permissions that block grants
Proposed migration, **not created**:
```sql
-- V13__org_admin_grantable_site_manager_auditor.sql  (PROPOSED, NOT APPLIED)
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN ('HOST_APPLICATION_VIEW', 'HOST_MILESTONE_MANAGE')
WHERE r.name = 'ORGANIZATION_ADMIN'
ON CONFLICT DO NOTHING;
```

Matrix change: ORGANIZATION_ADMIN goes from 50 to 52 permissions. No other role changes.

| OA can grant | Today | After V13 |
|---|---|---|
| ORGANIZATION_ADMIN, EV_OPERATOR, FLEET_MANAGER, FINANCE_VIEWER | yes | yes |
| SITE_MANAGER, AUDITOR | **no** | yes |
| CPO_ADMIN (approval and activation powers) | no | **no** (still lacks the 4 approval permissions) |
| HOST, DISCOM_OFFICER, DRIVER (account-type roles) | no | **no** |
| SUPER_ADMIN | no | no |

**Effect today:** none on any endpoint. No controller uses either permission yet; the Host endpoints arrive in Phase 4.

**Alternative (also least-privilege):** remove `HOST_MILESTONE_MANAGE` from SITE_MANAGER and `HOST_APPLICATION_VIEW` from AUDITOR now, and decide in Phase 4. This narrows the V3 matrix; I don't recommend it, because both are legitimate V3 duties.

**Rejected:** a separate list of grantable roles that bypasses the subset rule. It would reopen the puppet-account escalation path.

### How scope is preserved
- **Organization:** `assertCanManageTargetUser` still restricts an Organization Admin to users in its own organization, and moving a user to another organization is still refused (both tested).
- **Site:** SITE_MANAGER stays strictly site-scoped (`AccessControlService.isSiteScoped`). Phase 4 milestone endpoints must call `assertSiteAccess` for the property's site.
- **Property and host:** HOST data stays owner-only (`assertOwnedByCurrentUser`). Phase 4 application listings for staff must filter by the caller's organization, which the V3 design already requires.
- **Permissions alone grant nothing:** every resource check runs in the service layer whatever permission is held, as in the §5 tests.

### How AUDITOR stays read-only
- All 23 AUDITOR permissions are view, report or export permissions; `HOST_APPLICATION_VIEW` is read-only too.
- The existing test (`financeViewerAndAuditorCannotWriteAnything`, 0 of 58 writes accepted) covers it. Phase 4 adds the Host write endpoints to that test.

### Tests to add with V13 (after approval)
1. **Allowed:** an Organization Admin grants SITE_MANAGER, AUDITOR, EV_OPERATOR, FLEET_MANAGER and FINANCE_VIEWER to a user in its own organization → 200. Turn on the currently disabled test.
2. **Denied:** CPO_ADMIN, HOST, DISCOM_OFFICER, DRIVER and SUPER_ADMIN → 403.
3. **Other organization:** granting any role to a user in another organization, or moving a user into another organization → 403, unchanged.
4. **Self-escalation:** an Organization Admin changing its own roles → 403; a SITE_MANAGER or AUDITOR calling the role-assignment endpoint → 403.
5. **Excessive permissions:** a test-only role containing `SITE_ACTIVATE` → 403 for an Organization Admin.
6. **Migration:** on PostgreSQL, a fresh build and the V12→V13 upgrade both show ORGANIZATION_ADMIN with exactly 52 permissions, no other role changed, and V13 is idempotent.

## C. Plan for future security-configuration fixes (documentation only)

No secrets or logins were changed in this task.

1. **Missing `SPRING_PROFILES_ACTIVE`:**
   - Change `spring.profiles.active: ${SPRING_PROFILES_ACTIVE:dev}` so it has **no default**.
   - Make `dev` something you opt into: a run configuration or `.env` for local work, and `SPRING_PROFILES_ACTIVE=dev` in the documented start command.
   - Add a startup guard that stops the app if no profile is active.
   - Deployment templates set `prod` explicitly.
   - Test: starting with no profile exits with a clear message.
2. **Old committed JWT key in the dev defaults:**
   - Replace the dev fallback with a clearly marked placeholder, or generate a random key at dev startup.
   - Consequence: current dev sessions end, and users log in again.
   - Any environment that ever used the old key must get a new `JWT_SECRET`; treat the old key as compromised.
   - Needs your approval, and should be scheduled when you can accept the dev logouts.
3. **Production must stop if a secret is missing:**
   - Already done for `JWT_SECRET` (tested).
   - Extend the same fail-fast check to the CMS and Finance keys and webhook secrets when `mode=live`, and to the datasource variables (already required in `application-prod.yml`).
   - Add a production-profile startup test for each one.
4. **Keeping credentials out of logs and reports:**
   - Never log `Authorization` headers or request bodies of the auth endpoints.
   - Hide `/actuator/env` and `/configprops` in production, or mask them.
   - Keep the audit rule of ids and fingerprints only.
   - Reports list variable names only (as here).
   - Add a test that scans application logs from a full test run for JWT-shaped strings and BCrypt hashes.
   - Store backups like the one above outside the repository, with restricted access.

## Files changed in this remediation
- `backend/src/main/resources/application.yml`: `validate-on-migrate: true` (one line).
- `backend/src/test/java/com/orelse/evmobility/migration/FlywayPostgresMigrationTest.java`: the dev report now requires a clean validation.
- `docs/PHASE2_VERIFICATION_REPORT.md` (this addendum), `docs/PHASE_STATUS.md`, `docs/DATABASE_MIGRATIONS.md`.
- **Outside the project:** `D:\orelse\db_backups\orelse_ev_mobility_pre_v6_repair_20261214.dump` and the `orelse_backup_verify` database.
- **Database:** one Flyway history value, V6's checksum in `orelse_ev_mobility`, changed by `flyway repair`.
- **Not changed:** migrations V1–V12, all other configuration, secrets, credentials and application code.

## Remaining risks after remediation
| ID | Issue | Severity |
|---|---|---|
| VER-03 | Organization Admin cannot assign SITE_MANAGER or AUDITOR; awaiting approval of the 2-permission V13 | HIGH |
| CFG-1 | Default profile is `dev` | HIGH (pre-existing; plan C1) |
| WH-1 | Unsigned public CMS and Finance webhooks | HIGH (pre-existing, Phase 6) |
| ENV-1 | Shared or production databases that ran the original V6 will fail validation once this config is deployed | MEDIUM |
| CFG-2 | Dev JWT fallback is the previously committed key | MEDIUM (plan C2) |
| CO-1 | Manual connector-status endpoint and refund endpoint | MEDIUM (Phase 6) |
| V6-P | The original V6 content cannot be proven | LOW |
| VER-04r, VER-02, AUD-1 | As listed in §11 | LOW |
