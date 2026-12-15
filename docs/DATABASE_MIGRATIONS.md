# Database Migrations

Flyway, `backend/src/main/resources/db/migration`. Rules: applied migrations are never edited; new migrations are additive and idempotent; no user accounts are seeded.

| Version | Phase | Purpose | Type |
|---|---|---|---|
| V1–V9 | Pre-existing | Core schema, RBAC tables, seed roles/permissions, notifications | Unchanged |
| V10 | P2 | `organizations.org_type`, `users.user_type` (defaulted, with CHECKs); roles CPO_ADMIN, HOST, DISCOM_OFFICER; 31 permissions; V3 grants; removes 3 B2B grants from DRIVER | Additive + 1 targeted grant removal |
| V11 | P2 | `refresh_tokens` table (token id only, never the token) | Additive |
| V12 | P2 | Append-only trigger on `audit_logs` | Additive (trigger) |

## Verification (2026-12-14, PostgreSQL 16.16)

`FlywayPostgresMigrationTest` (opt-in; set `MIGRATION_TEST_PG_URL`):

- **Fresh database:** V1→V12 applies cleanly; the role matrix is asserted; UPDATE and DELETE on `audit_logs` are rejected.
- **Upgrade:** a `TEMPLATE` copy of the dev database (`orelse_ev_mobility`, at V9) was upgraded to V12. All 9 user ids and emails and all `user_roles` rows were identical before and after. Re-running applied 0 migrations. The source database was not touched.
- The real dev database was then migrated by a normal application start. Flyway reported "Successfully applied 3 migrations … now at version v12", and Hibernate `validate` passed.

Run it:

```
MIGRATION_TEST_PG_URL=jdbc:postgresql://localhost:5432/ MIGRATION_TEST_PG_USER=<user> MIGRATION_TEST_PG_PASSWORD=<pw> \
MIGRATION_TEST_CLONE_FROM=orelse_ev_mobility mvn test -Dtest=FlywayPostgresMigrationTest
```

The test only creates and drops `orelse_migration_test` and `orelse_upgrade_test`. Cloning needs the source database to have no open connections, so stop the backend first.

## Known history issue

The dev database records a checksum mismatch for **V6**: the file was edited after it was applied, before Phase 2. `validate-on-migrate: false` in `application.yml` already hides this. It was not repaired. Fixing it (`flyway repair` after confirming the V6 diff) is an owner decision.

## Recovery

Take a backup before running in any shared environment: `pg_dump -Fc <db> > before_v10.dump`.

| Migration | How to undo (DBA, manual) |
|---|---|
| V12 | `DROP TRIGGER IF EXISTS trg_audit_logs_append_only ON audit_logs; DROP FUNCTION IF EXISTS audit_logs_block_modification();` |
| V11 | `DROP TABLE IF EXISTS refresh_tokens;` (users must log in again only if the new code is still running) |
| V10 grants | Restore the old DRIVER grants: `INSERT INTO role_permissions (role_id, permission_id) SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN ('DASHBOARD_VIEW','SITE_VIEW','CHARGER_VIEW') WHERE r.name='DRIVER' ON CONFLICT DO NOTHING;` |
| V10 roles/permissions | Delete only if no user holds the new roles: `DELETE FROM role_permissions WHERE role_id IN (SELECT id FROM roles WHERE name IN ('CPO_ADMIN','HOST','DISCOM_OFFICER'));` then delete those roles, then the permissions with ids `b0000000-0000-0000-0000-00000000012x`–`19x` |
| V10 columns | `ALTER TABLE users DROP COLUMN user_type; ALTER TABLE organizations DROP COLUMN org_type;` (the Phase 2 code reads them, so roll the code back first) |

After a manual undo, delete the matching rows from `flyway_schema_history` so Flyway re-applies the migrations later. Rolling back the code to Phase 1 is compatible with V10–V12 left in place: the old code ignores the new columns and table. Exception: V12 blocks the old code's audit-log deletion, but no production code path deletes audit logs.

## V6 checksum mismatch (VER-01): resolved on dev 2026-12-14
- Resolved on `orelse_ev_mobility` only by an approved `flyway repair` after a verified backup; `validate-on-migrate` is now `true`. Evidence: `PHASE2_VERIFICATION_REPORT.md`, addendum A. Any other database that ran the original V6 still needs its own reviewed fix.

Original finding:
- `orelse_ev_mobility` records V6 checksum 24112815; the current file is 1970994026. The file was edited 69 s after it was applied.
- Normal Flyway validation therefore **fails** on that database. It starts only because `validate-on-migrate: false` (set before Phase 2).
- Fresh databases validate cleanly. No repair has been run. Recovery options and approvals: `docs/PHASE2_VERIFICATION_REPORT.md` §2.
- Read-only check: run `FlywayPostgresMigrationTest` with `MIGRATION_TEST_VALIDATE_DB=<db>`.

## Phase 3 migrations (2026-12-14)

| Version | Phase | Purpose | Type |
|---|---|---|---|
| V13 | P3 | `ROLE_ASSIGN_DELEGATED` permission (SUPER_ADMIN, ORGANIZATION_ADMIN); `role_assignment_rules` table with 5 Organization Admin rules | Additive, idempotent |
| V14 | P3 | DISCOM module: 13 tables (`discoms`, `discom_regions`, `discom_region_pincodes`, `discom_officers`, `discom_officer_regions`, `discom_config_codes`, `discom_integration_configs`, `electricity_connections`, `utility_meters`, `utility_meter_readings`, `discom_tariff_profiles`, `discom_requests`, `workflow_history`); append-only trigger on `workflow_history`; no seed data | Additive |

**Tested on PostgreSQL 16:**
- Fresh V1→V14.
- V9→V14.
- V12→V14: users, password hashes, role links, organizations and role permissions unchanged; no existing column altered.
- DB CHECKs and the trigger.

**Dev database:**
- Backup taken first: `D:\orelse\db_backups\orelse_ev_mobility_pre_v13_v14_20261214.dump`.
- Then migrated by a normal app start with validation on.
- Data unchanged except role_permissions 273 → 275.

**Recovery:**
- Both migrations only add objects, so leaving them in place is safe.
- Full rollback: restore the backup into a new database.
- Never edit or delete `flyway_schema_history` rows by hand.
- `workflow_history` and `audit_logs` reject UPDATE and DELETE by design.

## V15 (2026-12-14, Phase 3 closure)

| Version | Phase | Purpose | Type |
|---|---|---|---|
| V15 | P3 closure | `user_invitations`: token **hash** (CHECK `^[0-9a-f]{64}$`, unique), status PENDING/ACCEPTED/REVOKED/EXPIRED, expiry, invited/revoked by; partial unique index (one PENDING per user) | Additive |

**Tested on PostgreSQL 16:**
- Fresh V1→V15.
- V9→V15 (6 migrations).
- V12→V15 (3 migrations): users, password hashes, role links, organizations and role permissions unchanged; no existing column altered.
- The V15 constraints.
- Dev DB validation at V15.

**Dev database:**
- Backup first: `D:\orelse\db_backups\orelse_ev_mobility_pre_v15_20261214.dump` (42 table-data entries).
- Then applied by a normal app start with validation on.
- Before and after hashes and counts identical.

**Recovery:** the migration only adds a table, so leaving it is safe. Full rollback: restore the backup into a new database. Never edit `flyway_schema_history`.

**Proposed, not created:** V16 `documents` (see `docs/DOCUMENT_STORAGE_DESIGN.md` §4).


## V16 (2026-12-15, Phase 4): documents and host module

Additive only: tables `documents`, `host_document_requirements` (5 seeded rows), `host_profiles`, `host_properties`, `host_applications`, `host_approval_steps`, `host_milestones`, `cms_registrations`, plus the nullable unique column `sites.host_property_id`. No existing rows changed.

- Tested on PostgreSQL 16.16: fresh install to V16, upgrades from V9, V12 and V15, and validation of the dev database after V16 (`FlywayPostgresMigrationTest`, 5/5).
- Dev: backup `D:\orelse\db_backups\orelse_ev_mobility_pre_v16_20261215.dump`, verified by restoring it into `orelse_backup_verify_v16`. V16 applied at normal startup with `validate-on-migrate: true`. Data fingerprints before and after are identical.
- Recovery: restore the backup. Alternatively, drop the 8 tables and `sites.host_property_id` and remove the V16 history row, only if no host data must be kept, and only with owner approval.
