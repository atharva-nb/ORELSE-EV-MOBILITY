# Phase Status Report

Architecture reference: `docs/ORELSE_TECHNICAL_DESIGN_V3.md`. Decisions: `docs/IMPLEMENTATION_DECISIONS.md`.

## Phase 0: Preparation (2026-12-14) ✅

| Check | Result |
|---|---|
| V3 saved to `docs/` | Done. Byte-identical copy verified with `cmp`. |
| Toolchain | JDK 21.0.13 (note: the system `JAVA_HOME` points at JDK 17, so set `JAVA_HOME` to JDK 21 for builds), Maven 3.10.2, Node 24.12. The Maven wrapper has only `mvnw.cmd`. |
| Backend tests | `mvn test`: **13 run, 0 failures** (EnterpriseRbacSecurityTests 8, NotificationCenterTests 4, ApplicationTests 1). H2, no Flyway. |
| Frontend | `tsc --noEmit` clean, `vite build` OK (warning: main chunk > 500 kB). There are no frontend tests. |
| Database | PostgreSQL 16.16 reachable. Flyway V1–V9 all applied successfully. 37 tables. Seed data present (15 sites, 10 chargers, 15 connectors, 12 sessions, 10 finance_syncs, 9 users). `btree_gist` is available; **PostGIS is not installed/available**, so the design's no-PostGIS path applies (D8). |
| Schema drift | None: the app boots with `ddl-auto=validate` against the dev DB. |
| Backend startup / API | Starts in about 10 s on :8080 (dev profile, mock CMS/Finance). Login and data APIs work through the UI. |
| Frontend dev server | Vite on **:3000** (not 5173). |
| Git | Not initialised. Waiting for owner permission (D15). |

### Existing functionality to preserve
Login/JWT/refresh. RBAC (8 seeded roles, 39 permissions, org/site/fleet scoping). Sites, stations, chargers, connectors and tariffs. Sessions list/detail/start/stop/unlock. Meter readings. Fleets/vehicles/fleet drivers. Dashboard KPIs. Energy views. Finance status and payment callback. Reports. Notifications + SSE. Audit logs. CMS/Finance webhooks. Outbox inspection/dispatch.

### Known issues carried into later phases (from V3 §0/§2; none fixed yet)
- Session marked IN_PROGRESS/COMPLETED on command acceptance, not CMS confirmation (Phase 6).
- Webhook signatures unchecked; no inbound event dedup (Phase 6).
- Connector status written by ORELSE; `PATCH /connectors/{id}/status` overwrites CMS state (Phase 2/6).
- `processRefund` in ORELSE; mixed invoice/payment `BillingStatus` (Phase 6).
- Raw user UUID sent as CMS idTag (Phase 5/6).
- Dashboard card "Synced Revenue ₹41.8k: Sent to Southbound" labels submitted amounts as revenue (Phase 6).
- `ddl-auto: update` in dev config; secrets in `application.yml` (Phase 2 foundation, needs owner OK for config changes).
- `fleet_vehicles UNIQUE(vehicle_id, is_active)` bug (Phase 2 migrations).
- 9 pages fall back to `sampleData.ts` on API errors (Phase 7 cleanup or earlier).

## Phase 1: Light theme and UI foundation (2026-12-14) ✅

**Files created:** `frontend/src/styles/theme.css`, `frontend/src/styles/chartTheme.ts`, `frontend/src/context/ThemeContext.tsx`, `frontend/src/components/common/ThemeSelector.tsx`, `.claude/launch.json` (local preview config).
**Files modified:** `frontend/tailwind.config.js`, `frontend/index.html` (pre-paint theme script), `frontend/src/main.tsx`, `frontend/src/index.css`, `components/layout/{AppLayout,Sidebar,TopNavbar}.tsx`, `pages/SettingsPage.tsx` (Appearance card), `pages/{Dashboard,EnergyManagement}Page.tsx` (chart colors), plus class swaps across 14 pages (`text-white`→`text-heading` for 45 headings; primary buttons/focus rings → `primary` tokens).
**Database / backend:** no changes.

**Verification**
- `tsc --noEmit` clean. `vite build` succeeds.
- Browser check (logged in as the seeded Super Admin): Dashboard, Charging Sessions, Settings and Chargers in light and dark at 1366×860, and Dashboard plus the navigation drawer at 375×812. No console errors.
- Dark regression: computed colors equal the originals (canvas `rgb(11,17,32)`, card `rgb(15,23,42)`, primary button `rgb(5,150,105)`, heading `#fff`).
- Backend tests not re-run (no backend changes in this phase).

**Limitations**
- Verified visually on 5 of 15 pages. The rest use the same palette mechanism but were not screenshotted (Login, Sites, Vehicles, Fleets, Energy, Finance, Reports, Users, Audit, Access Denied).
- No automated visual-regression tests yet. Playwright snapshot tests are planned for when the test toolchain is approved (a new dev dependency).
- The theme preference is stored per device, not per user account.
- Status chips use the same hue families in both themes, with darker shades in light for contrast. They have not been audited against WCAG.

## Phase 2: Roles, backend security and DB foundation (2026-12-14) ✅ (with limitations below)

Details: [ROLE_PERMISSIONS.md](ROLE_PERMISSIONS.md), [API_AUTH_RBAC.md](API_AUTH_RBAC.md), [DATABASE_MIGRATIONS.md](DATABASE_MIGRATIONS.md), decisions #9–#20 in [IMPLEMENTATION_DECISIONS.md](IMPLEMENTATION_DECISIONS.md).

### Security gaps found and fixed
1. A refresh token (7 days) was accepted as a bearer access token → token `typ` claim.
2. EV_OPERATOR with no site assignment saw the whole organization → strictly site-scoped.
3. An org admin could grant any non-super role, including to themselves → `RoleGrantPolicy`.
4. Drivers held dashboard (revenue), all-sites and all-chargers read access → removed.
5. Drivers without an organization were blocked from their own sessions → driver-self check runs first.
6. A user without roles silently became DRIVER; `register` created unknown roles → fail closed.
7. Logout did not revoke anything; deactivation left refresh tokens valid → tracked, rotated, revocable refresh tokens.
8. Audit rows could be updated or deleted in the DB → append-only trigger.
9. JWT secret and integration keys were hard-coded in `application.yml` → env vars (dev-only fallbacks).
10. `ddl-auto: update` could drift the schema → `validate`.

### Test results (executed 2026-12-14)
- Backend `mvn test`: **33 run, 0 failures, 0 errors, 2 skipped**. The skipped tests are the opt-in PostgreSQL migration tests, which were run separately (below).
  - EnterpriseRbacSecurityTests 8/8 (one fixture change: the operator test user now gets an explicit site assignment, because of the operator scope fix)
  - NotificationCenterTests 4/4, application context 1/1
  - **Phase2SecurityTests 18/18 (new):** BCrypt hashing and login; failed-login audit; refresh-as-access rejected; invalid, tampered, expired and foreign-key tokens rejected; pre-Phase-2 tokens still valid; refresh rotation and reuse detection; logout revocation; no secrets in audit; no self role/status change; SUPER_ADMIN grant restricted; CPO_ADMIN cannot grant or manage ORGANIZATION_ADMIN but can manage operators; no role auto-creation; deactivate → 401 and tokens revoked → reactivate; cross-org user IDOR; operator site isolation; driver session IDOR and B2B denial; host ownership check; DISCOM region check fails closed; no-role account has no authorities.
- FlywayPostgresMigrationTest against PostgreSQL 16.16: **2/2 passed** (fresh V1→V12, and an upgrade of a copy of the dev database preserving all users and role links).
- Dev database migrated V9→V12 at app start; Hibernate `validate` passed; the app started in 8.1 s.
- Live API smoke test with seeded accounts: 11 roles, 9 users preserved; refresh-as-access 401; driver 403 on sites and dashboard, 200 on own sessions; operator@orelse.com sees 0 sites (see below).
- Frontend: `tsc --noEmit` clean; `vite build` OK (existing >500 kB chunk warning).
- Browser: a driver lands on Charging Sessions with a one-item nav; an invalid access token is refreshed silently; Sign out clears tokens and the refresh token is rejected afterwards (400); org admin sees Settings and User Management with all 11 roles in the filter.

### Frontend changes
- `axiosClient`: on 401, one shared refresh attempt, retry, else redirect to `/login?expired=true`.
- Logout sends the refresh token for revocation.
- `/` lands on the first page the user's permissions allow.
- Settings route and nav are guarded by `SETTINGS_MANAGE`.
- The User Management role picker offers only grantable roles; self-edits send profile fields only; the role filter lists all 11 roles.

### Limitations / open items
- **Seeded `operator@orelse.com` now sees no sites** until a site is assigned (User Management → Access). The data was not changed without approval.
- HOST and DISCOM_OFFICER scope checks exist and are unit-tested. Endpoint-level IDOR tests for properties and DISCOM requests come with those entities (Phases 3–4).
- No HOST, DISCOM or DRIVER portal UI yet (Phases 3–5). Those users only see what their permissions allow in the B2B shell.
- `CHARGER_STATUS_UPDATE` (manual connector status) and `FINANCE_REFUND` remain; Phase 6 handles them per the mandatory corrections.
- CMS/Finance webhook signature verification is not part of Phase 2 (Phase 6).
- Access tokens remain stateless for 24 h; disabled users are still blocked immediately because every request reloads the user from the DB.
- There is no frontend automated test runner; adding one needs a new dev dependency (owner approval).
- The V6 checksum mismatch in the dev DB history is pre-existing and left as is.

### Phase 2 verification (2026-12-14)
Verdict: **PASS WITH LIMITATIONS**. Full report: `docs/PHASE2_VERIFICATION_REPORT.md`.
48 tests run, 47 passed, 0 failed, 1 skipped (VER-03, awaiting decision), including 3 PostgreSQL migration tests.
Open: VER-01 (V6 checksum mismatch on the dev DB; Flyway validation fails, so the migration system is not fully healthy),
VER-03 (ORGANIZATION_ADMIN cannot assign SITE_MANAGER/AUDITOR under the V10 matrix). Fixed: VER-04 (legacy refresh tokens are single-use and revocable).

### Phase 2 remediation (2026-12-14)
- VER-01 **resolved on the dev database only**: backup taken and verified; `flyway repair` (V6 24112815 → 1970994026); `validate-on-migrate` back to `true`; startup validates 12 migrations; data unchanged. Shared or production databases are not repaired (risk ENV-1).
- VER-03 **open**: least-privilege V13 proposed (Organization Admin gets `HOST_APPLICATION_VIEW` and `HOST_MILESTONE_MANAGE` only); awaiting approval; not implemented.
- Tests: 48 run, 47 passed, 0 failed, 1 skipped (VER-03). Phase 3 not started.

## Phase 3: DISCOM management (2026-12-14) ✅ implemented; awaiting owner review
Full report: `docs/PHASE3_IMPLEMENTATION_REPORT.md`. This is V3 roadmap row **P5** ("Phase 3" in the owner's working roadmap).

- **VER-03 resolved** with a separate delegation policy (V13: `ROLE_ASSIGN_DELEGATED` + `role_assignment_rules`). Organization Admin can assign Site Manager, EV Operator, Fleet Manager, Finance Viewer and Auditor in its own organization without gaining their permissions. The proposed "give Organization Admin HOST_* permissions" V13 was **not** used.
- **DISCOM module (V14, 13 tables):**
  - DISCOMs, region hierarchy and PIN codes;
  - officers scoped to regions and their descendants;
  - per-DISCOM configuration codes (nothing hard-coded per state);
  - electricity connections with a status flow;
  - utility meters, readings and all-or-nothing CSV import;
  - consumption;
  - versioned tariff reference profiles with no overlaps (not used for driver pricing);
  - DISCOM requests with the V3 workflow;
  - append-only `workflow_history`;
  - adapter SPI with the **MANUAL adapter only**.
- **UI:** DISCOMs, Electricity Connections and DISCOM Requests pages, permission-guarded in routes, sidebar and backend.
- **Tests:** 69 run, 69 passed, 0 failed, 0 skipped, including 4 PostgreSQL migration tests (fresh, V9→V14, V12→V14, dev DB validation). `tsc` clean; `npm run build` OK.
- **Dev DB:** backed up, then migrated to V14 with validation on. Data unchanged except the 2 V13 grants (role_permissions 273 → 275).
- **Not done (needs decisions):**
  - electricity documents (D11 storage);
  - DOCUMENT/REST adapters (no DISCOM specs);
  - per-DISCOM workflow overrides;
  - invite-based onboarding (D-P3-3).
- Phase 4 not started.

## Phase 3 closure and Phase 4 readiness (2026-12-14) ✅ complete; awaiting approval for Phase 4
Report: `docs/PHASE4_READINESS_REPORT.md`. Storage design: `docs/DOCUMENT_STORAGE_DESIGN.md`.

- **Invitation-based activation implemented (V15).**
  - Single-use tokens, expiring after 72 hours; only their hashes are stored.
  - The invitee chooses the password.
  - Only SUPER_ADMIN may set another user's password, which closes D-P3-3.
  - UI: Invite User, an Invitations tab and a public /activate page.
- **Document storage:** provider-independent design only (StoragePort, local private disk for dev, draft V16). Not implemented, no provider chosen.
- **Dev-only DISCOM officer:** created through the APIs, limited to region UT-C1; 16/16 access checks pass.
- **Test data:** kept; IDs, dependencies and the cleanup SQL are documented.
- **Tests:** 79 run, 79 passed, 0 failed, 0 skipped, including 10 invitation security tests and 4 PostgreSQL migration tests. `tsc` clean; production build OK.
- **Dev DB:** backed up, then migrated to V15 with validation on; existing data identical before and after.
- Phase 4 not started.

## Security gate + Phase 4: Host Management (2026-12-15) ✅ implemented; awaiting owner review

- **Security gate passed first:** rate limits on login, refresh and public invitation endpoints; invitation-creation limit; per-account login lockout; concurrent activation tested; no-referrer on API and frontend; dev login prefill only in dev builds; no default Spring profile, and `ProfileSafetyGuard` stops unsafe profile setups.
- **Host module:** Become a Host page, Host portal, properties, private documents, applications with separate ORELSE and DISCOM approvals, milestones, a commissioning site, manual CMS registration, and activation through the single guarded `HostLifecycleService.activate`.
- **Migration V16** (additive) applied to dev after a verified backup; data fingerprints identical.
- **Tests:** 94 run, 93 passed, 1 skipped (that one passed on the rerun after V16). Frontend type-check and build pass. Browser checks in light, dark and mobile.
- **Not done or not live:** malware scanning (none, so production verification stays blocked), production storage provider, email provider, CMS and DISCOM APIs (all manual).
- Details: [PHASE4_IMPLEMENTATION_REPORT.md](PHASE4_IMPLEMENTATION_REPORT.md). Phase 5 not started.
