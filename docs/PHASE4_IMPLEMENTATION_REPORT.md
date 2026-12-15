# Phase 4 Implementation Report: Security Gate and Host Management

Date: 2026-12-15. Status: **implemented and verified on the dev environment; awaiting owner review.** Phase 5 has not started.

Everything marked "tested" below was executed in this task. Nothing is claimed for tests that were not run.

---

## 1. Invitation security gate: PASSED

The gate was completed before any Phase 4 code.

| Requirement | Result | Evidence |
|---|---|---|
| Tokens are cryptographically secure, single-use, expiring, stored only as hashes | Already true since V15; re-checked | `InvitationSecurityTests` (10) |
| Expiry, revocation and reuse enforced by the backend | Yes | `InvitationSecurityTests` |
| Concurrent activation: exactly one succeeds | **New test** | `SecurityGateTests.concurrentActivation…` |
| Raw tokens never in logs, audit, error responses | Yes; a test checks error bodies don't echo the token | `SecurityGateTests` |
| Browser telemetry | None exists in the frontend (searched) | Code inspection |
| Referrer leakage | **Fixed.** API sends `Referrer-Policy: no-referrer`; `index.html` has `<meta name="referrer" content="no-referrer">`. The token is in the URL fragment, which browsers never send. | `SecurityGateTests` + inspection |
| Rate limiting on login, refresh and public invitation endpoints | **New.** Per-IP fixed-window limits plus per-account login lockout; 429 with `Retry-After` | `SecurityGateTests` (4 tests) |
| Rate limiting on invitation creation | **New.** Per inviting user; audited as `INVITATION_RATE_LIMITED` | `SecurityGateTests` |
| Dev login credentials never prefilled outside development | **Fixed.** Prefill only when `import.meta.env.DEV` | Inspection; production build checked |
| Production cannot silently use dev config | **Fixed.** No default profile any more; `ProfileSafetyGuard` stops startup when no profile is active, when dev and prod are both active, or when dev points at a non-local database | `SecurityGateTests.profileGuard…` |

No existing secret was rotated and no user credential was changed.

**Limitation:** the rate limiter is in memory, so limits are per backend instance. A shared store (e.g. Redis) is needed before running more than one instance. `X-Forwarded-For` is ignored unless `RATE_LIMIT_TRUST_FORWARDED_FOR=true`, to stop clients spoofing their IP.

## 2. Host features implemented

- **Become a Host** public page (`/become-a-host`). It explains the process and that hosts join **by invitation**, because no email provider is configured.
- **Host portal** (`/host`, HOST role only): profile; properties list with status and missing-document count; add/edit property (address, PIN, GPS with "use my location", parking, ownership basis, expected capacity, charger preference, host-stated consumer number and load).
- **Property page**: details; electricity routing (DISCOM, region, connection; auto-routed from the PIN code where a region covers it, otherwise set by staff); document requirements and documents; starting an application.
- **Application page** (host and staff share it; buttons come from the backend's `allowedActions`):
  - Two separate approval cards: **ORELSE** and **DISCOM**. ORELSE approval needs the mandatory documents verified first. DISCOM approval comes only from a linked DISCOM request's decision, or "not required" with an uploaded evidence document and a reason.
  - Five milestones: document verification, site inspection, commercial agreement, installation, commissioning test. Waiving one requires notes.
  - **Commissioning site**: created explicitly, in the new `COMMISSIONING` status. Charging sessions are refused at such sites. A property can have at most one site (database unique keys on both sides).
  - **CMS registration** per charger, with a separate status from installation. It is recorded manually and labelled as such; heartbeat confirmation is a manual record, not a CMS API call.
  - **Activation** happens only in `HostLifecycleService.activate`, which re-runs all 7 checks under a row lock: status, ORELSE approved, DISCOM approved or not required, mandatory milestones, one site, a charger heartbeat confirmed within 72 hours, every connector has a tariff.
  - Request info / respond, withdraw, reject, cancel, and resubmitting as a new application linked to the old one.
  - Full history.
- **Staff list** (`/host-applications`) with a status filter.
- **Approval never activates anything on its own.** ORELSE approval, DISCOM approval, installation and CMS registration each change only their own record.

## 3. Files

### Created (backend)
- `db/migration/V16__documents_and_host_module.sql`
- `exception/TooManyRequestsException.java`
- `security/ratelimit/RateLimiter.java`, `RateLimitProperties.java`, `RateLimitFilter.java`
- `config/guard/ProfileSafetyGuard.java`, `resources/META-INF/spring.factories`
- `modules/documents/`: `entity/Document`, `repository/DocumentRepository`, `storage/StoragePort`, `storage/LocalPrivateDiskStorageAdapter`, `storage/UnconfiguredStorage`, `scan/MalwareScanPort`, `scan/NoScannerConfigured`, `service/ContentValidator`, `service/DocumentOwnerPolicy`, `service/DocumentService`, `dto/DocumentDtos`, `controller/DocumentController`
- `modules/discom/service/ElectricityConnectionDocumentPolicy.java`, `DiscomRequestStatusChanged.java`
- `modules/host/`: entities `HostProfile`, `HostProperty`, `HostApplication`, `HostApprovalStep`, `HostMilestone`, `CmsRegistration`, `HostDocumentRequirement`; their repositories; `dto/HostDtos`; services `HostAccess`, `HostPortalService`, `HostDocumentPolicy`, `HostLifecycleService`, `HostQueryService`; controllers `HostPortalController`, `HostApplicationController`
- Tests: `SecurityGateTests.java`, `HostModuleTests.java`, `config/guard/ProfileSafetyGuardAccess.java`

### Modified (backend)
- `GlobalExceptionHandler` (429 handler)
- `AuthServiceImpl` (account lockout)
- `InvitationService` (creation limit)
- `SecurityConfig` (no-referrer)
- `DiscomRequestService` (publishes a status-change event)
- `DiscomRegionPincodeRepository` (`findByPincode`)
- `SiteStatus` (+`COMMISSIONING`), `Site` (+`hostPropertyId`)
- `ChargingSessionServiceImpl` (refuses `COMMISSIONING` sites)
- `application.yml`: no default profile; multipart limits; storage, document and rate-limit settings
- `application-dev.yml`: local private storage; clean scan not required, dev only
- `pom.xml`: `spring-boot:run` uses the dev profile
- Tests: `application-test.yml`, `FlywayPostgresMigrationTest.java` (V16 assertions, V15→V16 upgrade, normalised constraint comparison)

### Created (frontend)
- `api/hostApi.ts`
- `components/host/DocumentsPanel.tsx`, `components/host/PropertyForm.tsx`
- `pages/BecomeHostPage.tsx`, `HostPortalPage.tsx`, `HostPropertyPage.tsx`, `HostApplicationsPage.tsx`, `HostApplicationDetailPage.tsx`

### Modified (frontend)
- `App.tsx` (routes)
- `components/layout/Sidebar.tsx` (Host Portal for the HOST role; Host Applications for reviewers)
- `components/auth/HomeRoute.tsx` (hosts land on `/host`)
- `components/common/StatusBadge.tsx` (new statuses)
- `types/index.ts` (`COMMISSIONING`)
- `pages/LoginPage.tsx` (dev-only prefill)
- `index.html` (no-referrer)

## 4. Migration V16 and its effects

V16 is additive only: 8 new tables, 1 new nullable column, no changes to existing data.

| Object | Purpose |
|---|---|
| `documents` | Metadata and opaque storage key for every private file; version chain via `replaces_document_id` (unique); status and scan status; SHA-256; size limited to 25 MB |
| `host_document_requirements` | Configurable required document types (5 seeded: 3 mandatory, 2 optional) |
| `host_profiles` | One per HOST user |
| `host_properties` | Properties; `site_id` unique |
| `sites.host_property_id` | New nullable column, unique: one site per property |
| `host_applications` | Partial unique index: at most one open application per property |
| `host_approval_steps` | One row per track (ORELSE, DISCOM); "not required" needs evidence, comment and decider |
| `host_milestones` | 5 types; WAIVED needs notes |
| `cms_registrations` | One per charger; source MANUAL or CMS_API |

**Dev database:**
1. Backed up first to `D:\orelse\db_backups\orelse_ev_mobility_pre_v16_20261215.dump`.
2. The backup was restored into `orelse_backup_verify_v16`: version 15, user fingerprint identical.
3. V16 then applied at normal startup with Flyway validation on.
4. Fingerprints before and after are **identical**: users (ids, emails, password hashes, organizations), user-role links, organizations, sites, chargers, sessions, DISCOMs, connections and requests.

Recovery: restore the V16 backup (`pg_restore`), or drop the 8 new tables and the `sites.host_property_id` column and delete the V16 history row. The second route is only safe if no host data needs keeping, and it needs your approval.

## 5. APIs

- **Documents** (`/api/v1/documents`): `GET /types`, `GET /` (by owner), `POST /` (multipart upload), `GET /{id}`, `GET /{id}/history`, `GET /{id}/content`, `POST /{id}/replace`, `POST /{id}/verify`, `POST /{id}/reject`.
  - Downloads are sent as attachments with `nosniff`, `no-store` and a sandbox CSP. Responses never include a storage key or path.
- **Host portal**:
  - `GET|PUT /api/v1/host/profile`
  - `GET|POST /api/v1/host/properties`, `PUT /api/v1/host/properties/{id}`
  - `POST /api/v1/host/properties/{id}/applications`
  - `GET /api/v1/host-properties/{id}`, `PUT /api/v1/host-properties/{id}/electricity`
  - `GET /api/v1/host-profiles`
- **Applications** (`/api/v1/host-applications`):
  - `GET /`, `/{id}`, `/{id}/history`, `/{id}/activation-check`
  - `POST /{id}/` + `submit`, `respond`, `withdraw`, `start-review`, `request-info`, `orelse-decision`, `discom/link`, `discom/not-required`, `start-installation`, `commissioning-site`, `cms-registrations`, `ready-for-activation`, `activate`, `cancel`
  - `PUT /{id}/milestones/{type}`, `PUT /{id}/cms-registrations/{rid}`
- **Changed:** `POST /api/v1/sessions/start` now returns 400 for a `COMMISSIONING` site. Login, refresh and the public invitation endpoints can now return 429.

## 6. Roles and permissions

**No new permissions and no role-matrix changes.** Phase 4 uses the permissions seeded in V10.

- **HOST:** own profile, properties, applications and documents only. Every other host's records return 404. No operator or charger access (the chargers API returns 403).
- **CPO_ADMIN, SITE_MANAGER:** their organization's applications (review, milestones, CMS registration, activation, as their permissions allow).
- **DISCOM_OFFICER:** read-only, limited to applications in their regions. Host contact details are hidden from them. They decide on the linked DISCOM request, not on the application itself.
- **AUDITOR:** read-only.
- **ORGANIZATION_ADMIN:** no host permissions. Managing invitations gives no Host or operational powers.
- **Separation of duties:** a reviewer can never decide on, or verify documents of, an application or property they applied for or uploaded.

## 7. Document storage

- **Implemented:**
  - Provider-independent `StoragePort`.
  - `LocalPrivateDiskStorageAdapter`, active only when `app.storage.provider=local` (dev). Files go outside the project, under `~/.orelse/private-storage`. Keys are random `yyyy/MM/uuid` names, written atomically.
  - With no provider configured (the production default), storage refuses every operation.
- **Validation:**
  - Size up to 25 MB.
  - Type is checked from the file's magic bytes (PDF, PNG, JPEG), and the extension must match.
  - PDFs carrying active content (`/JavaScript`, `/JS`, `/Launch`, `/EmbeddedFile`, `/RichMedia`, `/XFA`) are rejected.
  - Filenames are sanitised.
  - SHA-256 is recorded.
- **Malware scanning: NOT implemented.** `MalwareScanPort` is the integration point; the only implementation returns `NOT_SCANNED`. With `DOCUMENTS_REQUIRE_CLEAN_SCAN=true` (the default outside dev), **documents cannot be verified in production until a scanner is connected**. This is deliberate.
- **History and audit:** every upload, replace, verify and reject writes history and an audit event.
- **No cloud provider was selected or configured.**

## 8. Tests (executed 2026-12-15)

Command: `mvn -o test`, with the PostgreSQL test variables set. Then the migration test again with `MIGRATION_TEST_VALIDATE_DB=orelse_ev_mobility` after V16 was applied.

| Test class | Tests | Passed | Failed | Skipped |
|---|---|---|---|---|
| SecurityGateTests (new) | 8 | 8 | 0 | 0 |
| HostModuleTests (new) | 6 | 6 | 0 | 0 |
| InvitationSecurityTests | 10 | 10 | 0 | 0 |
| DiscomModuleTests | 14 | 14 | 0 | 0 |
| Phase2SecurityTests | 18 | 18 | 0 | 0 |
| Phase2VerificationTests | 20 | 20 | 0 | 0 |
| EnterpriseRbacSecurityTests | 8 | 8 | 0 | 0 |
| NotificationCenterTests | 4 | 4 | 0 | 0 |
| OrelseEvMobilityApplicationTests | 1 | 1 | 0 | 0 |
| FlywayPostgresMigrationTest (full run) | 5 | 4 | 0 | 1 (dev DB not yet at V16) |
| FlywayPostgresMigrationTest (rerun after V16, with dev validation) | 5 | 5 | 0 | 0 |

**Full suite: 94 tests, 93 passed, 0 failed, 1 skipped.** The skipped test passed on the rerun.

What the Host tests cover:
- the full lifecycle, with ORELSE and DISCOM tracks independent and activation possible only through the guard;
- DISCOM rejection, then resubmission as a new application;
- host, organization and region isolation (404 or 403 with no data leaked);
- an applicant can never decide on their own application;
- documents validated by content (fake PDFs, active content, type mismatch);
- property documents locked once submitted.

The migration tests cover a fresh install to V16, upgrades from V9, V12 and V15, and validation of the dev database.

Two test-expectation fixes were made (the product behaviour was correct):
- A role without host read permission gets 403 rather than 404.
- The full suite exposed charging-session rows left by other test classes in the shared test database. `HostModuleTests` now cleans those too.

The drift comparison now treats two printed forms of the same CHECK expression as equal. PostgreSQL prints them differently after a dump and restore; the restored V15 backup shows the same form, so this is not a schema difference.

**Frontend:** `tsc --noEmit` passes and `npm run build` succeeds. Only the existing chunk-size warning remains.

## 9. Browser checks (dev, 2026-12-15)

Done in the built-in browser against the running backend at V16.

- **Host, mobile width:**
  - Invitation accepted. The test account is `dev-host-check@orelse.local`; its password was random, never displayed or stored.
  - Profile created, property registered.
  - Three valid documents uploaded. An HTML file renamed `.pdf` was rejected.
  - Download goes through the authenticated API (200).
  - Application created and submitted; the host sees only Withdraw.
  - `/chargers` page denied, and the chargers API returns 403.
- **Super admin, desktop width, light theme:**
  - Review started.
  - ORELSE approval was refused until the documents were verified (correct).
  - Three documents verified, then ORELSE approved.
  - **The DISCOM track stayed "Not started" and the application stayed "Under review".**
  - The activation checks list the unmet items.
- **Dark theme and the public Become a Host page** checked.
- **No script errors** in the console; the only console entries are the expected API refusals above.
- **Bugs found and fixed:**
  1. With no host profile yet, the portal showed an empty profile and an error.
  2. Errors from dialog actions appeared behind the dialog.
  3. "Host Portal" appeared in the super admin's sidebar.
- **Not checked in the browser:**
  - The DISCOM link and decision path, commissioning site, CMS registration and activation. These are covered by `HostModuleTests` only.
  - The file-picker upload button. The browser tool can't drive a native file dialog; uploads were done through the same API calls the panel makes.

## 10. Remaining issues and external dependencies

1. **Malware scanner:** none. Production document verification stays blocked until one is chosen (decision needed).
2. **Storage in production:** no provider is configured; local disk is dev only. A provider must be chosen and approved (no paid service was set up).
3. **Email provider:** none. Hosts are invited and the admin copies the link.
4. **CMS:** charger registration and heartbeat are recorded manually. There is no CMS API, so nothing is claimed to be live.
5. **DISCOM:** manual workflows only; no DISCOM API.
6. **Rate limiter:** in memory, per instance.
7. **Host list endpoints** filter in memory; they need paging and filtering in the database before large volumes.
8. **Dev still uses `ddl-auto: update`** (left unchanged, as before). Production uses `validate`.
9. **Public station listing** (`sites.is_public`) is deferred to Phase 5.

## 11. How to run

The backend now needs an explicit profile. `mvn spring-boot:run` selects `dev` through the pom. Running the jar needs `SPRING_PROFILES_ACTIVE=dev` or `prod`; without one, startup stops with a clear message.

```powershell
cd D:\orelse\EV_MOBILITY\backend; mvn spring-boot:run
```
```powershell
cd D:\orelse\EV_MOBILITY\frontend; npm run dev
```

**Production additionally needs:**
- `SPRING_PROFILES_ACTIVE=prod`
- `JWT_SECRET`
- the datasource variables
- `STORAGE_PROVIDER`, once one is approved; until then document operations are refused
- optionally `DOCUMENTS_REQUIRE_CLEAN_SCAN` and `RATE_LIMIT_TRUST_FORWARDED_FOR`

**Dev storage folder:** `ORELSE_STORAGE_DIR`, default `%USERPROFILE%\.orelse\private-storage`.

## 12. Existing functionality and data

- All 80 tests from earlier phases still pass, alongside the 14 new ones.
- Dev data fingerprints are identical before and after V16.
- No migration from V1–V15 was edited.
- Flyway validation stayed on; no repair was run.
- No users, operational records or DISCOM test records were deleted.

**Records added to the dev database:**
- user `dev-host-check@orelse.local` (HOST) and its invitation;
- host profile "UI Check Hospitality Pvt Ltd";
- property "UI Check Mall";
- application `HA-20261215-24495`;
- 3 test documents (files under the dev storage folder);
- the audit and history rows from these actions.

Also created: the database `orelse_backup_verify_v16` (the backup restore check), which can be dropped.
