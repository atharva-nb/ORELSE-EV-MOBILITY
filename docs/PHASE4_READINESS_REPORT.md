# Phase 4 Readiness Report (2026-12-14)

**Phase 3 closure is complete. Phase 4 (Become a Host) has NOT started** and waits for your approval.

| Task | Result |
|---|---|
| A. Document storage architecture | Designed; **not implemented** (`docs/DOCUMENT_STORAGE_DESIGN.md`). No provider selected. |
| B. Invitation-based activation | **Implemented and tested** (V15, backend, UI). |
| C. Dev-only DISCOM officer | Created through the normal APIs on the local dev DB; 16/16 access checks pass. |
| D. Test data | Kept; inventory and cleanup procedure below. Nothing deleted. |
| E. Verification | 79/79 backend tests (incl. PostgreSQL), `tsc` clean, production build OK, browser checks OK. |

---

## 1. Document storage architecture (summary)
Full design: `docs/DOCUMENT_STORAGE_DESIGN.md`.
- **Private storage only.** A `StoragePort` interface with a free local private-disk adapter for dev; an S3-compatible adapter (MinIO or cloud) only after the D11 decision. There are no public URLs, and storage keys are random and never returned to clients.
- **Metadata in PostgreSQL** in one `documents` table (draft V16 in the design; **not created**). Replacements are new versions linked by `replaces_document_id`; history goes to the existing append-only `workflow_history` and `audit_logs`.
- **Authorization per owner type**, in the service: Host ownership, organization/site scope and DISCOM region scope. Out-of-scope reads return 404; nobody can verify their own upload.
- **Validation:** 25 MB limit, PDF/PNG/JPEG allow-list checked by magic bytes, dangerous PDF features rejected, SHA-256 hash, sanitized file names. Malware scanning is a hook with no scanner yet.
- **Downloads** are streamed by the backend after the authorization check, with no-store, nosniff and sandbox headers, and audited.

## 2. Invitation security (implemented)
**Flow:**
1. An administrator invites a person. The account is created **disabled** with status `INVITED` and a random password nobody knows.
2. The admin receives a one-time link `…/activate#token=…`. The token is in the URL **fragment**, which browsers never send to servers.
3. The invitee opens it, sees name, organization, roles and expiry, and **chooses their own password**.
4. The account becomes ACTIVE.

| Requirement | How it is met | Verified by |
|---|---|---|
| Organization Admin invites only permitted roles in its own organization | Invitation creation reuses the user-creation checks: organization scope, `RoleGrantPolicy` (V13 delegation), site and fleet scope | `organizationAdminCannotInviteOutsideItsAuthority` (SUPER_ADMIN, DISCOM_OFFICER, HOST, DRIVER, CPO_ADMIN, other org, other org's site all 403; Auditor, Finance Viewer, Site Manager and EV Operator cannot invite) |
| Super Admin keeps broader authority | Super Admin may invite any role into any organization | `superAdminRetainsBroaderAuthority` |
| Single-use, expiring tokens | 256-bit random token; status PENDING → ACCEPTED/REVOKED/EXPIRED; accept takes a row lock; expiry 72 h (`app.invitations.ttl-hours`, 1–336); a 15-minute sweep marks overdue ones EXPIRED | `inviteeChoosesThePasswordAndTheTokenWorksOnce`, `expiredInvitationsCannotBeUsedAndExpiryIsAudited` |
| Only token hashes stored | `token_hash` = SHA-256 hex (DB CHECK `^[0-9a-f]{64}$`, unique). The token appears once in the create/re-issue response only. | Unit test checks the stored value ≠ token; PostgreSQL test shows a raw token is rejected by the CHECK |
| User chooses the password | Accept sets the password: 10–128 characters, at least one letter and one digit, must not contain the email name | Weak-password cases in the test |
| No reuse or escalation | Reused, revoked or expired tokens get one generic 400 (no detail leak); reuse is audited. Roles are fixed at invitation time. Max one PENDING invitation per user (partial unique index). An invited account cannot be enabled directly (400). Deactivating it kills the link. | `revocationAndReissueAreScopedAndInvalidateOldLinks`, `deactivatingAnInvitedAccountKillsTheLinkAndItCannotBeEnabledDirectly` |
| Puppet-account risk (D-P3-3) closed | **Only SUPER_ADMIN may set another user's password** (`POST /users`, `PUT /users/{id}`, `POST /auth/register`). Everyone may change their own. Other admins must invite. | `onlySuperAdminCanSetAnotherUsersPassword` |
| Audit | `INVITATION_CREATED`, `INVITATION_RESENT`, `INVITATION_REVOKED`, `INVITATION_EXPIRED` (system), `INVITATION_ACCEPTED`, `INVITATION_REUSE_REJECTED`, plus the existing `USER_CREATED` | Tests assert the actions |
| Tokens not in logs | The token is never logged or put in audit details; the public endpoints take it in the JSON body, not the URL | The test captures the whole application log output and asserts the token is absent. On the live dev backend, the generated password and tokens were checked absent from the log and audit table (0 matches). |
| Existing accounts and login preserved | V15 is additive; existing users untouched (verified byte-for-byte on dev, §5) | All 69 earlier tests still pass |

**New endpoints:**
- `POST /api/v1/users/invitations` (USER_CREATE)
- `GET /api/v1/users/invitations` (USER_VIEW; Organization Admin sees its own organization only)
- `POST /api/v1/users/invitations/{id}/revoke` and `/resend` (USER_CREATE + same scope and grant checks as managing that user)
- **Public:** `POST /api/v1/auth/invitations/inspect`, `POST /api/v1/auth/invitations/accept`

**UI:**
- User Management: "Invite User" replaces "Add System User". There is no password field when creating, and the password field shows only for Super Admin or yourself when editing.
- A one-time link dialog with Copy.
- A new **Invitations** tab with status filter, revoke and new link.
- A public **/activate** page, which removes the token from the address bar immediately.

**Limitations:**
- **No email service is configured**, so the admin copies the link to the invitee manually. Email delivery needs a provider decision (D-INV-1).
- **No rate limit on the two public endpoints.** Tokens are 256-bit, so guessing is infeasible, but a general rate limiter is still recommended before public internet exposure (D-INV-2).
- **Super Admin can still set passwords directly** (break-glass). This is intentional and audited.

## 3. DISCOM officer verification (Task C)
`scripts/dev/create_dev_discom_officer.py` refuses to run unless the API host is localhost. It uses only the normal APIs (no migration), so the account cannot appear in any other environment by deploying the app.
- **Account:** `dev-discom-officer@orelse.local`, role DISCOM_OFFICER only, created by invitation and activated with a generated password.
- **The password is not in any doc or log.** It is stored only in `D:/orelse/dev_credentials/discom_officer.dev.txt`, outside the project.
- **Assignment:** DISCOM `ZZ-UITEST`, region **UT-C1 only** (a circle under zone Z1).

**Results (actual run, 16/16 passed):**
- **Sees:** only its own DISCOM, and only connection `UITEST-0002` (UT-C1), which it can open.
- **Hidden (404):**
  - `UITEST-0003` (sibling circle UT-C2);
  - `UITEST-0001` (zone Z1, above its region);
  - the zone-level request is not listed.
- **Denied (403):**
  - creating tenant connections and managing DISCOM master data;
  - `/users`, `/sites`, `/chargers`, `/sessions`, `/finance`, `/audit-logs`, `/users/invitations`.

Re-run any time:
```powershell
$env:ORELSE_DEV_ADMIN_PASSWORD = '<local dev admin password>'; python -I D:\orelse\EV_MOBILITY\scripts\dev\create_dev_discom_officer.py
```

## 4. Test data in the dev database (Task D): kept, not deleted

| Record | ID | Created by |
|---|---|---|
| DISCOM `ZZ-UITEST` | `df9fd607-a4bc-4d44-b865-dbe6ecd4ed4a` | Phase 3 UI check |
| Integration config (MANUAL) | discom_id `df9fd607-…ed4a` | Phase 3 UI check |
| Region Z1 (ZONE) | `9e2e2968-7df9-4ab4-9bda-a517c6759ca9` | Phase 3 UI check |
| Region UT-C1 (CIRCLE under Z1) | `21be4e60-7601-4122-bd41-ddb1cf216a7c` | Task C |
| Region UT-C2 (CIRCLE under Z1) | `5d55a631-0c16-47dc-85a9-3b1ebe70457a` | Task C |
| Config codes LT-COMM, LT-EV, LOAD_ENH, CT-3P | `93e6b9a5-fd13-4aeb-93b6-5916d0ebbca7`, `67a9e7e1-57f6-4dd9-aaaa-405ed1fe8407`, `c8b23aa6-2f3b-44d9-b96e-8c41214f4377`, `d6a023dc-a84d-4414-a601-8e8316e3e431` | Phase 3 UI check |
| Connection UITEST-0001 (Z1; Metro org; site Ghadage Patil Industry) | `37cddc5e-71cb-40a9-a063-11d4a072c875` | Phase 3 UI check |
| Connection UITEST-0002 (UT-C1) | `3a3f2245-c7eb-4d4c-8179-8c1f16e84c2c` | Task C |
| Connection UITEST-0003 (UT-C2) | `b8bc59e1-10cb-4df3-812c-0649d419386c` | Task C |
| Meter UITEST-M1 (on UITEST-0001) | `bc995b2a-75e1-41b3-8ffb-948b42493c17` | Phase 3 UI check |
| Readings (2) | `8ac448b7-0130-4414-bea4-0d427174c18d`, `2d520aba-a03c-4fb8-af80-f59fbd604dc0` | Phase 3 UI check |
| Request DR-ZZ-UITEST-20261214-34200 | `aa1ef062-f530-4e3c-8637-85512ea09c75` | Phase 3 UI check |
| Officer assignment (dev officer → ZZ-UITEST) | `55753305-22cb-44ef-a4fd-ce187b9fea9d` | Task C |
| Officer region link (→ UT-C1) | `08f32bc2-4be2-42c1-b396-b78e1f9e1875` | Task C |
| User dev-discom-officer@orelse.local | `bf0f0e9c-a9ac-4b66-bad5-938c2b541dfa` | Task C |
| User dev-invite-check@orelse.local (EV_OPERATOR, HQ; password random and discarded) | `2b1b7499-b02f-48df-9b0d-3df167b273e7` | Task E browser check |
| Invitations (2, ACCEPTED) | `e3fb0492-1aeb-404a-aedc-3d90f9412f24`, `49a978e9-67ec-4f0a-b53d-9d241dfce215` | Tasks C/E |
| workflow_history (2 rows, DISCOM_REQUEST) and related audit_logs rows | append-only | all |

**Dependencies (foreign keys, from `pg_constraint`):**
- `utility_meter_readings` → `utility_meters` → `electricity_connections` and `discoms`.
- `discom_requests` → `electricity_connections`, `discom_regions` and `discoms`.
- `discom_officer_regions` → `discom_officers` and `discom_regions`.
- `discom_region_pincodes` → `discom_regions`.
- `discom_regions` → `discom_regions` (parent) and `discoms`.
- `discom_config_codes`, `discom_integration_configs`, `discom_tariff_profiles`, `discom_officers` and `electricity_connections` → `discoms`.
- `user_invitations` → `users` (ON DELETE CASCADE).
- `workflow_history` and `audit_logs` hold IDs as plain values (no FK) and are append-only by trigger.

**Safe cleanup procedure (for later approval; do not run yet):**
1. Take and verify a backup (`pg_dump -Fc`, then `pg_restore -l`), as before each migration.
2. In one transaction, in this order:
```sql
BEGIN;
DELETE FROM utility_meter_readings WHERE meter_id = 'bc995b2a-75e1-41b3-8ffb-948b42493c17';
DELETE FROM utility_meters        WHERE id = 'bc995b2a-75e1-41b3-8ffb-948b42493c17';
DELETE FROM discom_requests       WHERE id = 'aa1ef062-f530-4e3c-8637-85512ea09c75';
DELETE FROM electricity_connections WHERE discom_id = 'df9fd607-a4bc-4d44-b865-dbe6ecd4ed4a';
DELETE FROM discom_officer_regions WHERE officer_id = '55753305-22cb-44ef-a4fd-ce187b9fea9d';
DELETE FROM discom_officers       WHERE discom_id = 'df9fd607-a4bc-4d44-b865-dbe6ecd4ed4a';
DELETE FROM discom_config_codes   WHERE discom_id = 'df9fd607-a4bc-4d44-b865-dbe6ecd4ed4a';
DELETE FROM discom_integration_configs WHERE discom_id = 'df9fd607-a4bc-4d44-b865-dbe6ecd4ed4a';
DELETE FROM discom_region_pincodes WHERE region_id IN (SELECT id FROM discom_regions WHERE discom_id = 'df9fd607-a4bc-4d44-b865-dbe6ecd4ed4a');
DELETE FROM discom_regions WHERE discom_id = 'df9fd607-a4bc-4d44-b865-dbe6ecd4ed4a' AND parent_id IS NOT NULL;
DELETE FROM discom_regions WHERE discom_id = 'df9fd607-a4bc-4d44-b865-dbe6ecd4ed4a';
DELETE FROM discoms        WHERE id = 'df9fd607-a4bc-4d44-b865-dbe6ecd4ed4a';
-- Optional, separate decision: the two dev users (invitations cascade; refresh tokens and site access must go first).
-- DELETE FROM refresh_tokens WHERE user_id IN ('bf0f0e9c-a9ac-4b66-bad5-938c2b541dfa','2b1b7499-b02f-48df-9b0d-3df167b273e7');
-- DELETE FROM user_roles     WHERE user_id IN (...same...);
-- DELETE FROM users          WHERE id IN (...same...);
COMMIT;
```
3. **Leave `workflow_history` and `audit_logs` rows in place.** They are append-only evidence; removing them would mean disabling the triggers, which is not recommended. They only hold IDs, so nothing breaks.
4. Re-run the row counts and confirm only the listed rows are gone, and that Flyway validation still succeeds.
5. Delete `D:/orelse/dev_credentials/discom_officer.dev.txt` if the officer user is removed.

Alternative without SQL: set the DISCOM to INACTIVE through the UI. This hides it from non-admins and keeps everything.

## 5. Migration status
| Item | State |
|---|---|
| Migrations | V1–V15. **V15 `user_invitations` is new** (additive: one table, one partial unique index, two indexes, CHECKs). V1–V14 unchanged. |
| Flyway validation | `validate-on-migrate: true`; dev DB validated at V15 (`[VER-01] successful=true`). No `flyway repair` used. |
| PostgreSQL tests | Fresh V1→V15; V9→V15 (6 migrations); V12→V15 (3 migrations; users, passwords, role links, organizations and role permissions unchanged; no existing column altered); V15 constraints (hash format, one pending per user, status values); dev DB validation. 4/4 pass. |
| Dev DB upgrade | Backup `D:\orelse\db_backups\orelse_ev_mobility_pre_v15_20261214.dump` (217 KB, 42 table-data entries). Applied by normal app start. Before/after hashes of users (incl. password hashes, status, enabled), user_roles, organizations, sites and role_permissions, plus counts of chargers, sessions, discoms and connections: **identical**. |
| Proposed next | V16 `documents` (draft in the storage design; awaiting approval). Host tables per V3 in Phase 4. |
| Schema drift | Unchanged: the two pre-existing Hibernate-named unique constraints (VER-02) |

## 6. Host workflow dependencies (what Phase 4 needs)
| Dependency | State |
|---|---|
| Invitation-based activation (no admin-chosen passwords) | ✅ done (prerequisite you set) |
| HOST role and permissions (`HOST_PROFILE_MANAGE_OWN`, `HOST_APPLICATION_SUBMIT`, `_VIEW`, `_REVIEW`, `HOST_MILESTONE_MANAGE`) | ✅ exist since V10. No endpoints use them yet. |
| Host ownership check (`assertOwnedByCurrentUser`) | ✅ exists (Phase 2); endpoints arrive in Phase 4 |
| DISCOM track (DISCOM requests, officer region scope) | ✅ Phase 3; a Host application will **link** to a `discom_request`, and approval is never implied |
| Append-only `workflow_history` | ✅ Phase 3; reused for host application and milestone status |
| Document storage | ⏳ design approved in principle; **implementation needs D-DOC-1..2 before Host uploads** |
| Host self-registration (public sign-up for HOST, not an admin invitation) | ⏳ Phase 4 scope: needs email ownership verification. Without an email/SMS provider (D-INV-1) this can only be invitation-based or manually verified. **Decision needed.** |
| Maps / geocoding for property coordinates | ⏳ V3 recommends MapLibre + OpenStreetMap; manual lat/long entry works without it |
| CMS registration milestone | Manual milestone only; no CMS API (D1) |
| Host earnings | Display-only from Finance; no Finance API (D3), so not in Phase 4 |

## 7. Remaining security risks
| Severity | Risk | Status / plan |
|---|---|---|
| HIGH | Unset `SPRING_PROFILES_ACTIVE` falls back to development defaults (pre-existing) | Plan documented in Phase 2 remediation; needs your approval |
| HIGH | CMS and Finance webhooks accept unsigned requests (pre-existing) | Planned for the charging phase |
| MEDIUM | Dev JWT key is the formerly committed key | Rotation logs everyone out; needs approval |
| MEDIUM | No rate limiting on login and the public invitation endpoints | Recommend before internet exposure (D-INV-2) |
| MEDIUM | The login page pre-fills the dev admin email and password (pre-existing) | Recommend removing for any non-local build; it is in the bundle |
| LOW | Invitation links are delivered manually (copy/paste) | Email provider decision D-INV-1 |
| LOW | Super Admin can still set passwords (break-glass) | Intentional; audited |
| Closed | D-P3-3 puppet-account risk | Closed by invitation-only onboarding for non-Super-Admins |

## 8. External integration dependencies (unchanged)
- **DISCOM APIs:** manual only. A DISCOM adapter needs an official specification, credentials and authorization.
- **CMS (D1):** no API specification. Host CMS registration stays a manual milestone; charging uses a simulator only when that phase starts.
- **Finance (D3):** no API specification. No host earnings.
- **Email/SMS:** none configured. Invitations are delivered manually.
- **Object storage:** none selected (D11).

## 9. Outstanding decisions
| # | Decision | Recommendation |
|---|---|---|
| D-DOC-1 | Private storage directory and its backup | `D:/orelse/private_storage`; back up with the DB |
| D-DOC-2 | Malware scanner, and whether production verification requires CLEAN | Yes, require CLEAN in production; self-hosted ClamAV |
| D-DOC-3 / D11 | Production storage provider | Defer; MinIO (free) or cloud only with approval |
| D-DOC-4 / D10 | Document retention | Agreement term + 8 years (legal to confirm) |
| D-DOC-5 | Approve migration V16 `documents` as drafted | Approve with Phase 4 |
| D-INV-1 | Email provider for invitations and host sign-up verification | Choose before public Host sign-up; until then Hosts are invited |
| D-INV-2 | Rate limiting for public auth endpoints | Add a simple per-IP limiter before internet exposure |
| D-P4-1 | Host onboarding: public self-registration vs. invitation-only at launch | Invitation-only until D-INV-1 is settled |
| D-P4-2 | Remove the dev credential prefill from the login page | Yes, show it only in dev builds |
| D-P3-4 | Remove the UI test data (§4) | Keep for now (your decision); cleanup procedure ready |
| — | Drop the `orelse_backup_verify` database (Phase 2) | Still pending |


---

## Update 2026-12-15: Phase 4 implemented

- **Invitation security:** the gate passed; see section 1 of [PHASE4_IMPLEMENTATION_REPORT.md](PHASE4_IMPLEMENTATION_REPORT.md). Rate limiting and removing the dev login prefill outside development (section 9 decisions) are now **done**.
- **Document storage:** implemented as designed in DOCUMENT_STORAGE_DESIGN.md, as V16 (VARCHAR(64) is used for `sha256` instead of CHAR(64)). Production storage provider and malware scanner are **still open decisions**.
- **Migration status:** V16 applied to dev with validation on after a verified backup (`orelse_ev_mobility_pre_v16_20261215.dump`). Fresh install and upgrades from V9, V12 and V15 pass on PostgreSQL 16.
- **Still outstanding:** email provider (public host sign-up), storage provider, malware scanner, CMS API, DISCOM APIs, a shared rate-limit store for multiple instances.
- **Test data added in Phase 4 browser checks:** listed in section 12 of the implementation report. The DISCOM UI test records are untouched.
