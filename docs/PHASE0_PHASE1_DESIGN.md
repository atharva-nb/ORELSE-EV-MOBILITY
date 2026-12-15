# ORELSE EV Mobility — Final Architecture & Implementation Plan (Phase 0 / Phase 1)

**Status:** Phase 1A design closure — **awaiting explicit implementation approval**  
**Date:** 2026-12-11  
**Revision:** Authoritative closure of CMS session reliability, migration preflight, nearby discovery, CMS instance identity/retention, and Phase 1A scope conflicts  
**Constraint:** Design document only. No application code, Flyway files, or database changes in this revision.

---

## Approved decisions (locked — unchanged)

| # | Decision | Implication |
| :---: | :--- | :--- |
| 1 | **Modular monolith** (Spring Boot), extractable domain boundaries | One deployable |
| 2 | Property → site only after **both** approvals **and** ops checks; installation & CMS registration separate from approval | Distinct tracks |
| 3 | Keep `chargers.cms_charger_id` + add `cms_external_mappings` | Backward compatible |
| 4 | B2C `drivers` ≠ `fleet_drivers`; one `users` identity; optional fleet→driver link | No duplicate identities |
| 5 | Separate **`CPO_ADMIN`** with independent permissions | Org/site/charger scoped |
| 6 | Shared frontend packages in **Phase 1C** | After app boundaries |
| 7 | Storage abstraction: local (dev) / S3-compatible (prod) | Private authorized downloads |

**Non-negotiables:** preserve existing features; Flyway for schema; no duplicate tables; UUID PKs; timestamptz; no shared DB with CMS/Finance; dual-approval gate before site activation.

---

## Legend: enforcement layers

Used throughout this document:

| Tag | Meaning |
| :--- | :--- |
| **[DB]** | Enforced by PostgreSQL constraint / index / CHECK / FK / trigger / privilege |
| **[SVC]** | Enforced in Spring service layer (must not rely on UI alone) |
| **[API]** | Contract / HTTP semantics / DTO validation |
| **[TEST]** | Required automated test |

---

## 1. Final system architecture

### 1.1 Context

```mermaid
flowchart TB
  subgraph Clients["Client applications"]
    B2B["web-b2b\n(current frontend/)"]
    HOST["web-host\n(new)"]
    B2C["web-b2c\n(new)"]
    MOB["mobile Expo\n(after B2C APIs)"]
  end

  subgraph Monolith["ORELSE Modular Monolith — Java 21 / Spring Boot 3.3"]
    API["REST /api/v1 + SSE"]
    SEC["JWT · RBAC · AccessControlService"]
    subgraph Domains["Domain modules"]
      IAM[auth]
      DIS[discoms]
      HST[hosts]
      SIT[sites]
      CHG[chargers]
      SES[sessions]
      FLT[fleets]
      DRV[drivers]
      FINM[finance sync]
      NTF[notifications]
      AUD[audit]
      DOC[documents]
    end
    subgraph Adapters["Integration adapters"]
      CMSA[CMS]
      FINA[Finance]
      DISA[DISCOM MANUAL→REST]
      OUT[outbox + errors]
      STO[StoragePort]
    end
    DB[(PostgreSQL)]
  end

  subgraph External["External — separate DBs"]
    CMS[Charging CMS / OCPP]
    FIN[Southbound Finance]
    OBJ[S3-compatible store]
  end

  Clients --> API --> SEC --> Domains
  Domains --> DB
  Domains --> Adapters
  CMSA <--> CMS
  FINA <--> FIN
  STO --> OBJ
```

### 1.2 Package map

| Module | Package | Notes |
| :--- | :--- | :--- |
| IAM / Audit | `modules.auth`, `modules.audit` | Reuse |
| DISCOM | `modules.discoms` **NEW** | |
| Hosts | `modules.hosts` **NEW** | Approvals, properties, apps |
| Drivers | `modules.drivers` **NEW** | B2C profile only — charging reuses `sessions` |
| Documents | `modules.documents` **NEW** | StoragePort |
| Sites / Chargers / Sessions / Fleets / Finance / Notifications | existing modules | Extend carefully |
| CMS / Finance / Outbox / DISCOM adapters | `integration.*` | External systems only |

CMS and Southbound Finance remain external. No OCPP server. No payment/invoice engine inside ORELSE.

---

## 2. Site activation & lifecycle consistency

### 2.1 Authoritative status sources

| Concern | Authoritative store | Replica / projection |
| :--- | :--- | :--- |
| Dual approval (`orelse_*`, `discom_*`, `overall_*`) | **`host_applications` only** | Never stored as source of truth on `sites` |
| Installation progress | **`host_applications.installation_status`** while application-driven | After site exists: **mirrored** to `sites.installation_status` |
| CMS registration progress | **`host_applications.cms_registration_status`** while application-driven | After site exists: **mirrored** to `sites.cms_registration_status` |
| Operational site state (`ACTIVE`, `MAINTENANCE`, …) | **`sites.status`** | — |
| Legacy inventory (no host application) | **`sites`** with `installation_status` / `cms_registration_status` = `NOT_APPLICABLE` | No application row |

**Rule:** Before a site row exists, only `host_applications` holds install/CMS tracks. After `convert-to-site` succeeds, both rows must stay in sync for those two fields. Approval fields never move to `sites`.

### 2.2 Synchronization protocol **[SVC]**

All mutations to installation or CMS registration after conversion **must** go through a single service method, e.g. `HostSiteLifecycleService.updateInstallationStatus(applicationId, …)` / `updateCmsRegistrationStatus(…)`, which:

1. Loads `host_applications` with pessimistic lock (`SELECT … FOR UPDATE`).  
2. Validates transition.  
3. Updates `host_applications.*_status`.  
4. If `sites.host_application_id = application.id` (or `host_properties.site_id` set), updates the linked `sites` mirror columns in the **same transaction**.  
5. Writes `audit_logs` (and optional `approval_history` only for approval decisions — not for install/CMS).  
6. Commits.

**Direct PATCH on `sites.installation_status` / `cms_registration_status` is forbidden** for application-linked sites (API returns 409/403). Legacy sites (`host_application_id IS NULL`) may update site-only fields via existing site APIs without application sync.

### 2.3 Transactional convert-to-site **[SVC][API][TEST]**

`POST /properties/{id}/convert-to-site` (or equivalent) runs in **one DB transaction**:

1. Lock property + winning application (`FOR UPDATE`).  
2. Run **activation guard** (section 2.5).  
3. Reject if `property.site_id IS NOT NULL` or any `sites.property_id = property.id` (**duplicate conversion**).  
4. Create `sites` row (`status = OPS_READY` or `ACTIVE` per policy — recommended: create as `OPS_READY` then call shared `activateSite` if all gates pass, or create directly as `ACTIVE` only if guard includes activation). **Preferred:** create site as `OPS_READY`, copy mirrored install/CMS statuses, set FKs both ways, then transition to `ACTIVE` via `SiteActivationService.activate(siteId)` in same transaction if guard satisfied.  
5. Set `host_properties.site_id`, `sites.property_id`, `sites.host_application_id`, `sites.discom_id`, `sites.discom_connection_id`.  
6. Set `sites.activated_at` only when status becomes `ACTIVE`.  
7. On any failure: full rollback; no partial site; property remains unconverted.

**Failure handling:** CMS/network calls are **not** performed inside the convert transaction. CMS registration is a prior track. If post-commit side effects fail (notification), compensate via outbox — do not leave inconsistent FKs.

### 2.4 Uniqueness & duplicate prevention

| Rule | Layer |
| :--- | :--- |
| One property → at most one site: **`sites.property_id` UNIQUE** (NULLs allowed for legacy) | **[DB]** |
| `host_properties.site_id` UNIQUE (already planned) | **[DB]** |
| Convert API idempotent: second call returns existing site or 409 Conflict | **[SVC][API][TEST]** |
| Partial unique index optional: one non-terminal application per property (section 3.4) | **[DB]** |

### 2.5 Activation guard (single shared function) **[SVC][TEST]**

`SiteActivationService.assertCanActivate(site)` / `assertCanConvert(property)`:

| Check | Legacy site (`host_application_id IS NULL`) | Host-derived site |
| :--- | :--- | :--- |
| Dual approval | Skipped | `overall_status = APPROVED` AND both sides `APPROVED` |
| Installation | `installation_status = NOT_APPLICABLE` OR `COMPLETED` | Must be `COMPLETED` |
| CMS registration | `NOT_APPLICABLE` OR go-live policy (`REGISTERED`) | Must meet go-live policy (`REGISTERED`) |
| Utility connection | Skipped if no connection | Verified if DISCOM config requires |
| Chargers mapped | Existing ops rules | Required commissioned chargers have `cms_charger_id` + mapping row |

**Every API that can set `sites.status = ACTIVE` must call this guard**, including:

- `POST /properties/{id}/convert-to-site`  
- `PUT/PATCH /sites/{id}` when status changes to ACTIVE  
- Any internal admin “activate” endpoint  
- Bulk import / seed tools (except historical Flyway V2/V5 seeds already applied)

**[TEST]** Parameterized tests: activation denied when either approval missing; denied when install incomplete; denied when CMS not registered; allowed for legacy NOT_APPLICABLE; allowed when all gates pass.

### 2.6 Lifecycle diagram

```mermaid
stateDiagram-v2
  [*] --> PropertyDraft
  PropertyDraft --> ApplicationSubmitted
  ApplicationSubmitted --> DualReview
  DualReview --> Rejected: either rejects
  DualReview --> ChangesRequested
  ChangesRequested --> DualReview: resubmit
  DualReview --> ApplicationApproved: BOTH approved

  ApplicationApproved --> InstallEligible: installation_eligible_at set
  InstallEligible --> InstallationInProgress
  InstallationInProgress --> InstallCompleted: installation_status=COMPLETED

  InstallCompleted --> CmsInProgress
  CmsInProgress --> CmsRegistered: cms_registration_status=REGISTERED

  CmsRegistered --> SiteCreated: convert-to-site TX
  SiteCreated --> SiteActive: activation guard

  note right of ApplicationApproved
    Authority: host_applications
    install/CMS still NOT_STARTED
  end note
```

---

## 3. Database ER & integrity

### 3.1 ER diagram

```mermaid
erDiagram
  ORGANIZATIONS ||--o{ USERS : has
  ORGANIZATIONS ||--o{ SITES : owns

  DISCOMS ||--o{ DISCOM_REGIONS : has
  DISCOMS ||--o{ DISCOM_OFFICERS : employs
  DISCOMS ||--o{ DISCOM_CONNECTIONS : meters
  DISCOMS ||--o{ DISCOM_TARIFF_PROFILES : versions
  DISCOMS ||--o| DISCOM_INTEGRATION_CONFIGS : configures
  DISCOM_REGIONS ||--o{ DISCOM_OFFICERS : scopes
  USERS ||--o| DISCOM_OFFICERS : account

  USERS ||--o| HOSTS : account
  HOSTS ||--o{ HOST_PROPERTIES : owns
  HOST_PROPERTIES ||--o{ HOST_APPLICATIONS : applies
  HOST_APPLICATIONS }o--|| DISCOMS : assigned
  HOST_APPLICATIONS }o--o| DISCOM_REGIONS : region
  HOST_APPLICATIONS ||--o{ HOST_DOCUMENTS : docs
  HOST_APPLICATIONS ||--o{ APPROVAL_TASKS : tasks
  HOST_APPLICATIONS ||--o{ APPROVAL_HISTORY : history
  HOST_APPLICATIONS ||--o| DISCOM_CONNECTIONS : connection
  HOST_PROPERTIES ||--o| SITES : converts_to
  HOST_DOCUMENTS }o--|| STORED_OBJECTS : file

  SITES ||--o{ STATIONS : contains
  STATIONS ||--o{ CHARGERS : contains
  CHARGERS ||--o{ CONNECTORS : has

  USERS ||--o| DRIVERS : b2c
  DRIVERS ||--o{ DRIVER_VEHICLES : owns
  DRIVERS }o--o| DRIVER_VEHICLES : default_vehicle
  DRIVERS ||--o{ STATION_FAVOURITES : favourites
  USERS ||--o{ CHARGING_SESSIONS : initiates
  DRIVERS ||--o{ CHARGING_SESSIONS : "optional driver_id"
  CHARGING_SESSIONS ||--o| FINANCE_SYNCS : syncs

  FLEETS ||--o{ FLEET_DRIVERS : assigns
  USERS ||--o{ FLEET_DRIVERS : user
  DRIVERS ||--o{ FLEET_DRIVERS : optional_link

  CMS_EXTERNAL_MAPPINGS }o--o| ORGANIZATIONS : scoped
```

### 3.2 Existing tables — REUSE

`organizations`, `users`, `roles`, `permissions`, `user_roles`, `role_permissions`, `user_site_access`, `user_fleet_access`, `sites`, `stations`, `chargers`, `connectors`, `tariff_references`, `fleets`, `vehicles`, `fleet_vehicles`, `fleet_drivers`, `charging_sessions`, `meter_readings`, `finance_syncs`, `integration_outbox`, `integration_errors`, `audit_logs`, `notifications`, `notification_user_states`, `notification_preferences`

### 3.3 Existing tables — ALTER

#### `sites`

| Change | Enforcement |
| :--- | :--- |
| `property_id UUID NULL` FK → `host_properties` ON DELETE SET NULL | **[DB]** FK |
| **`UNIQUE (property_id)`** — one site per property (PostgreSQL allows multiple NULLs) | **[DB]** |
| `discom_id`, `discom_connection_id`, `host_application_id` nullable FKs | **[DB]** |
| `installation_status` DEFAULT `'NOT_APPLICABLE'` | **[DB]** + CHECK |
| `cms_registration_status` DEFAULT `'NOT_APPLICABLE'` | **[DB]** + CHECK |
| `activated_at TIMESTAMPTZ NULL` | **[DB]** |
| Expand `status` CHECK values | **[DB]** |
| Legacy rows: ACTIVE + NOT_APPLICABLE | **[DB]** migration UPDATE only for NULL defaults |

#### `fleet_drivers`

| Change | Enforcement |
| :--- | :--- |
| `driver_id UUID NULL` FK → `drivers` ON DELETE SET NULL | **[DB]** |
| Same-user rule: `drivers.user_id = fleet_drivers.user_id` | **[SVC]** primary; **[DB]** via trigger `fleet_drivers_driver_user_match` OR deferrable composite pattern | 
| Existing `(fleet_id, user_id)` UNIQUE preserved | **[DB]** |

#### `charging_sessions` (B2C linkage — additive)

| Change | Enforcement |
| :--- | :--- |
| ADD `driver_id UUID NULL` FK → `drivers` ON DELETE SET NULL | **[DB]** |
| Index `idx_sessions_driver` | **[DB]** |
| If `driver_id` set → `drivers.user_id` must equal `charging_sessions.user_id` | **[SVC][TEST]** |
| Existing `user_id`, `vehicle_id` (fleet vehicle), `fleet_id` unchanged | Preserve B2B |
| Optional later: `driver_vehicle_id` UUID NULL FK → `driver_vehicles` | **[DB]** nullable; B2C private cars |

Do **not** create a parallel sessions table.

#### `chargers`

Keep `cms_charger_id` UNIQUE NOT NULL. Dual-write to `cms_external_mappings` **[SVC]**.

### 3.4 New tables & constraints

#### Constraint classification policy

- **Status enums, FKs, uniqueness, non-negative numbers, lat/long ranges, APPROVED overall rule:** prefer **[DB]** CHECK / UNIQUE / FK.  
- **Cross-table business graphs** (host owns property, region∈discom, connection consistency): **[DB]** where expressible with composite FKs; else **[SVC]** + **[TEST]**.  
- **State machines / concurrency:** **[SVC]** + optimistic/`FOR UPDATE` + **[TEST]**.

---

#### `discoms`

CHECK `status IN ('ACTIVE','INACTIVE')`; lat/long N/A. Indexes on `state_code`, `status`.

---

#### `discom_regions`

`UNIQUE (discom_id, region_code)`. FK `discom_id` ON DELETE CASCADE.

---

#### `discom_officers`

`UNIQUE (discom_id, user_id)`.  
**Region∈DISCOM:** **[SVC]** on write: if `region_id` not null, `discom_regions.discom_id` must equal `discom_officers.discom_id`.  
Optional **[DB]**: composite FK `(discom_id, region_id)` → `discom_regions(discom_id, id)` requiring unique `(id, discom_id)` on regions (add `UNIQUE(id, discom_id)` redundant with PK but enables composite FK).

**Recommended [DB]:**  
`ALTER TABLE discom_regions ADD CONSTRAINT uq_discom_regions_id_discom UNIQUE (id, discom_id);`  
`discom_officers` FK `(region_id, discom_id)` → `(id, discom_id)`.

---

#### `discom_connections`

FKs to discom, property, application.  
**Consistency [SVC][+DB where possible]:**

- `application.discom_id = connection.discom_id`  
- `application.property_id = connection.property_id`  
- `property.host_id` consistent with application host  

CHECK: `sanctioned_load_kw IS NULL OR sanctioned_load_kw > 0`.  
Partial UNIQUE `(discom_id, consumer_number) WHERE consumer_number IS NOT NULL`.

---

#### `discom_tariff_profiles` (effective-dated versions)

| Column | Notes |
| :--- | :--- |
| id | UUID PK |
| discom_id | FK CASCADE |
| profile_code | NOT NULL |
| name | NOT NULL |
| effective_from | DATE NOT NULL |
| effective_to | DATE NULL = open-ended |
| energy_rate_per_kwh | CHECK NULL OR >= 0 |
| demand_charges_json / metadata_json | |
| is_active | BOOLEAN — soft hide; history retained |
| version_no | INT NOT NULL DEFAULT 1 |

**Uniqueness (revised):**  
~~`UNIQUE (discom_id, profile_code)`~~ **removed** (blocked history).  

Replace with:

- **[DB]** `UNIQUE (discom_id, profile_code, effective_from)`  
- **[DB]** CHECK `effective_to IS NULL OR effective_to >= effective_from`  
- **[SVC][TEST]** On insert/update: no overlapping period for same `(discom_id, profile_code)`  
  overlap condition: `existing.effective_from <= new.effective_to_or_infinity AND new.effective_from <= existing.effective_to_or_infinity`  
- Prefer exclusion constraint if using `daterange` + `gist`:  
  **[DB]** `USING GIST (discom_id WITH =, profile_code WITH =, daterange(effective_from, coalesce(effective_to,'infinity'), '[]') WITH &&)` via `btree_gist` — **optional** if extension is approved and available.

##### Tariff overlap concurrency when `btree_gist` is unavailable **[SVC][TEST]**

Do **not** rely on check-then-insert without locking (TOCTOU race).

**Required serialization (Phase 1A default if gist unavailable):**

1. Begin transaction (`READ COMMITTED` or stricter).  
2. Acquire **transaction-scoped advisory lock** keyed by `(discom_id, profile_code)`, e.g.  
   `SELECT pg_advisory_xact_lock(hashtext(discom_id::text || ':' || profile_code));`  
   Equivalent: lock a dedicated `discom_tariff_profile_locks(discom_id, profile_code)` row with `SELECT … FOR UPDATE` (upsert lock row first).  
3. Load existing versions for that key; validate no overlap with the candidate range.  
4. Insert/update the version row.  
5. Commit (advisory lock released automatically).

Concurrent second writer blocks on the same key, then re-validates and fails with 409 if overlap remains.

**[TEST]** Two parallel threads insert overlapping ranges for the same `(discom_id, profile_code)` → exactly one succeeds; the other receives a conflict; no overlapping rows remain in DB.

**Selection algorithm [SVC]:**  
`applicable = WHERE discom_id=? AND profile_code=? AND effective_from <= :asOf AND (effective_to IS NULL OR effective_to >= :asOf) AND is_active ORDER BY effective_from DESC LIMIT 1`.

---

#### `discom_integration_configs`

`discom_id` UNIQUE. Secrets as `*_secret_ref` only. CHECK `adapter_type IN ('MANUAL','REST',…)`.

---

#### `hosts` / `host_properties`

Geo **[DB]:**  
`CHECK (latitude BETWEEN -90 AND 90)`, `CHECK (longitude BETWEEN -180 AND 180)`.  
`estimated_load_kw IS NULL OR estimated_load_kw > 0`.  
`site_id` UNIQUE FK → sites.

---

#### `host_applications`

| Constraint | Layer |
| :--- | :--- |
| FK host, property, discom, region | **[DB]** |
| **Host owns property:** composite FK `(property_id, host_id)` → `host_properties(id, host_id)` after `UNIQUE(id, host_id)` on properties | **[DB]** |
| **Region∈DISCOM:** composite FK `(discom_region_id, discom_id)` → `discom_regions(id, discom_id)` | **[DB]** |
| Status CHECKs for orelse/discom/overall/installation/cms enums | **[DB]** |
| **`CHECK (overall_status <> 'APPROVED' OR (orelse_approval_status = 'APPROVED' AND discom_approval_status = 'APPROVED'))`** | **[DB]** mandatory |
| **One active application per property:** partial unique index  
  `UNIQUE (property_id) WHERE overall_status NOT IN ('REJECTED','WITHDRAWN')`  
  *(Decision: **multiple concurrent non-terminal applications NOT allowed**.)* | **[DB]** |
| Terminal statuses may allow a new application after REJECTED/WITHDRAWN | **[SVC]** creates new row |

Add `WITHDRAWN` to overall/side statuses as needed for host cancellation.

---

#### `stored_objects`

CHECK `storage_provider IN ('LOCAL','S3')`.  
CHECK `size_bytes > 0`.  
CHECK `char_length(checksum_sha256) = 64`.  
`storage_key` UNIQUE.  
`original_file_name` stored sanitized copy; raw user name separate optional `client_file_name`.

---

#### `host_documents`

FK application CASCADE; `stored_object_id` RESTRICT.  
CHECK `virus_scan_status IN ('PENDING','CLEAN','INFECTED','FAILED')`.  
**[SVC]** Download allowed only if `virus_scan_status = 'CLEAN'` AND `status = 'ACTIVE'`.

---

#### `approval_tasks`

CHECK `task_type IN ('ORELSE_REVIEW','DISCOM_REVIEW')`.  
CHECK `status IN ('OPEN','CLAIMED','COMPLETED','CANCELLED')`.  
**Prevent duplicate active tasks:**  
**[DB]** `UNIQUE (application_id, task_type) WHERE status IN ('OPEN','CLAIMED')` (partial unique index).

**Concurrency [SVC][TEST]:** claim uses `UPDATE … SET status='CLAIMED', assignee=?, version=version+1 WHERE id=? AND status='OPEN' AND version=?` — 0 rows → 409 Conflict. Decide similarly with `FOR UPDATE` on application + task.

---

#### `approval_history` (append-only)

No `updated_at`/`version`.  
**[SVC]** repository exposes only `save`/`find` — no update/delete methods.  
**[DB]** Prefer DB role privileges: revoke UPDATE/DELETE on `approval_history` from app user (document in ops runbook).  
**[TEST]** Attempted modification via service API fails.

ON DELETE RESTRICT from application (preserve history if app archived; prefer soft-cancel apps over hard delete).

---

#### `drivers` / `driver_vehicles` / `station_favourites`

1. Create `drivers` **without** FK on `default_vehicle_id` (column NULL).  
2. Create `driver_vehicles`.  
3. **[DB]** `ALTER TABLE drivers ADD CONSTRAINT fk_drivers_default_vehicle FOREIGN KEY (default_vehicle_id) REFERENCES driver_vehicles(id) ON DELETE SET NULL`.  
4. **[SVC]** default vehicle must belong to same driver.  
5. `station_favourites` UNIQUE `(driver_id, station_id)`.  
6. Favourites only for stations on `sites.status = ACTIVE` **[SVC]**.

---

#### `cms_external_mappings`

| Column | Notes |
| :--- | :--- |
| organization_id | NULL = platform-global mapping |
| cms_provider | Logical provider code |
| cms_instance_code | VARCHAR(50) NOT NULL. Stable configured CMS **account, tenant, or instance** identity. See §5.6. `'DEFAULT'` is temporary only for one verified existing instance |
| entity_type | SITE/STATION/CHARGER/CONNECTOR/… |
| internal_entity_id | UUID |
| external_entity_id | VARCHAR(100) |
| status | ACTIVE/INACTIVE |

**Uniqueness [DB]:**

1. `UNIQUE (cms_provider, cms_instance_code, entity_type, external_entity_id)`  
2. `UNIQUE (cms_provider, cms_instance_code, entity_type, internal_entity_id)`  

External IDs are unique **per** `(cms_provider, cms_instance_code, entity_type)`, not across instances or organizations. **[SVC]** When `organization_id` is set, the internal entity must belong to that organization. See §5.6.

**Compatibility with `cms_charger_id` [SVC][TEST]:**

- Writes to charger still require `cms_charger_id`.  
- Dual-write mapping row: `entity_type=CHARGER`, `external_entity_id = cms_charger_id`, provider/instance defaults.  
- Backfill migration copies existing chargers.  
- Reads for CMS commands continue to use `chargers.cms_charger_id` as primary; mapping table used for non-charger entities and multi-instance routing.

---

### 3.5 Cross-table integrity matrix

| Rule | DB | SVC | TEST |
| :--- | :---: | :---: | :---: |
| Application.host_id = property.host_id | ✓ composite FK | ✓ | ✓ |
| Application.region.discom_id = application.discom_id | ✓ composite FK | ✓ | ✓ |
| Connection.discom/property/application aligned | partial FK + SVC | ✓ | ✓ |
| One non-terminal application per property | ✓ partial UNIQUE | ✓ | ✓ |
| One site per property | ✓ UNIQUE sites.property_id | ✓ convert | ✓ |
| overall APPROVED ⇒ both approved | ✓ CHECK | ✓ derive | ✓ |
| No duplicate OPEN/CLAIMED tasks per type | ✓ partial UNIQUE | ✓ | ✓ |
| fleet_driver.driver same user | trigger/SVC | ✓ | ✓ |
| session.driver same user | | ✓ | ✓ |
| Tariff no overlap | gist/SVC | ✓ | ✓ |
| Document download CLEAN only | | ✓ | ✓ |

---

## 4. Dual approval, history, concurrency

### 4.1 Fields

- `orelse_approval_status` — only `APPROVAL_ORELSE_ACT`  
- `discom_approval_status` — only `APPROVAL_DISCOM_ACT`  
- `overall_status` — system-derived; **[DB]** CHECK prevents illegal APPROVED  
- `installation_status` / `cms_registration_status` — separate APIs; never via decide  

### 4.2 Derivation **[SVC]** (then persisted; DB validates APPROVED case)

```
REJECTED if either REJECTED
else CHANGES_REQUESTED if either CHANGES_REQUESTED
else APPROVED if both APPROVED
else IN_REVIEW if either IN_REVIEW or exactly one APPROVED
else PENDING
```

On first transition to APPROVED: set `installation_eligible_at`.

### 4.3 History **[SVC][DB][TEST]**

Every decide → one `approval_history` insert in same TX as status update. No updates/deletes.

### 4.4 Claim / decide concurrency **[SVC][TEST]**

- Optimistic locking on `approval_tasks.version` and `host_applications.version`.  
- Claim: conditional UPDATE status OPEN→CLAIMED.  
- Decide: requires CLAIMED by same user (or SUPER_ADMIN override) OR OPEN auto-claim in one TX.  
- Double-decide → 409.  
- **[TEST]** concurrent claim with two threads → exactly one success.

---

## 5. B2C charging architecture (complete)

Driver profile + favourites are **not** the full B2C product. Charging reuses **`charging_sessions`**, **`meter_readings`**, **`finance_syncs`**, **`CmsClient`**, existing session APIs — extended, not replaced.

### 5.1 Relationship model

| Concept | Mapping |
| :--- | :--- |
| B2C identity | `users` + `drivers` |
| Private vehicle | `driver_vehicles` (not `vehicles` fleet registry) |
| Session | Existing `charging_sessions` with `user_id = drivers.user_id`, optional `driver_id`, optional `driver_vehicle_id` |
| Fleet session | Existing path: `fleet_id` + `vehicle_id` + `user_id`; `driver_id` optional if linked |
| Live telemetry | `meter_readings` + existing `/sessions/{id}/live` |
| Billing refs | `finance_syncs` only (invoice/payment status from Southbound) |

### 5.2 CMS session reliability (authoritative)

Existing code today (`ChargingSessionServiceImpl`) sets `IN_PROGRESS` when remote-start HTTP is accepted and sets `COMPLETED` when remote-stop is called. **Phase 1A must change that behavior** to the rules below. This is a behavior correction of the session service, not a new session table.

#### 5.2.1 Allowed transitions **[SVC][TEST]**

| From | To | Allowed cause |
| :--- | :--- | :--- |
| `REQUESTED` | `STARTING` | Local command accepted for dispatch |
| `REQUESTED` | `FAILED` | CMS rejects the command, or command cannot be sent after local validation failure that is recorded as a session |
| `REQUESTED` | `CANCELLED` | User or operator cancels before dispatch completes |
| `STARTING` | `IN_PROGRESS` | **CMS start confirmation only** |
| `STARTING` | `FAILED` | CMS rejects start, start-confirmation timeout with reconciled non-start, or audited reconciliation |
| `STARTING` | `CANCELLED` | User/operator cancel while still unconfirmed, after CMS is told to abort when a transaction id exists |
| `IN_PROGRESS` | `STOPPING` | Remote-stop **accepted or sent**; charging not yet confirmed stopped |
| `IN_PROGRESS` | `COMPLETED` | CMS stop confirmation (including a stop that arrives without a prior local stop request) |
| `IN_PROGRESS` | `FAILED` | CMS fault event or audited reconciliation to a failed terminal state |
| `STOPPING` | `COMPLETED` | **CMS stop confirmation only** |
| `STOPPING` | `FAILED` | Stop-confirmation timeout with reconciled failure, or audited reconciliation |
| `COMPLETED`, `FAILED`, `CANCELLED` | — | **Terminal.** No further status changes |

Any other transition is rejected.

```mermaid
stateDiagram-v2
  [*] --> REQUESTED
  REQUESTED --> STARTING
  REQUESTED --> FAILED
  REQUESTED --> CANCELLED
  STARTING --> IN_PROGRESS: CMS start confirmation
  STARTING --> FAILED
  STARTING --> CANCELLED
  IN_PROGRESS --> STOPPING: remote stop accepted
  IN_PROGRESS --> COMPLETED: CMS stop confirmation
  IN_PROGRESS --> FAILED
  STOPPING --> COMPLETED: CMS stop confirmation
  STOPPING --> FAILED
  COMPLETED --> [*]
  FAILED --> [*]
  CANCELLED --> [*]
```

**[API]** Remote-start HTTP acceptance does **not** mean charging started. The session stays `STARTING`.  
**[API]** Remote-stop HTTP acceptance does **not** mean charging stopped. The session becomes `STOPPING`, not `COMPLETED`.  
**[SVC]** `IN_PROGRESS` and final `COMPLETED` require a CMS confirmation event.

#### 5.2.2 What the current CMS adapter actually supports

Inspected contract (do not assume more):

| Capability | Present today |
| :--- | :--- |
| Outbound `remoteStartTransaction`, `remoteStopTransaction`, `unlockConnector`, `resetCharger` | Yes (`CmsClient`) |
| Remote-start response fields `status`, `transactionId`, `message` | Yes |
| Inbound `POST /integration/cms/session-event` with `eventType` `START` or `STOP`, `cmsChargerId`, `connectorIndex`, `cmsTransactionId`, `meterReadingKwh`, `stopReason`, `timestamp` | Yes |
| Inbound meter values and status notifications | Yes |
| Provider sequence number | **No** |
| Provider idempotency key on webhooks | **No** |
| CMS session-status query API | **No** |

Sequence numbers, provider idempotency keys, and a session-status query are **integration requirements**, enabled only when `cms_integration` configuration for that `cms_instance_code` declares them. Until a provider documents them, ORELSE must not call or require them.

#### 5.2.3 Event identity, deduplication, ordering **[SVC][DB][TEST]**

Persist each inbound session event in an append-only `cms_session_events` log (Phase 1A table; not a second session entity):

| Column | Rule |
| :--- | :--- |
| `cms_provider`, `cms_instance_code` | From charger mapping, not from an untrusted body alone |
| `external_session_id` | Provider transaction id (`cmsTransactionId` today) |
| `local_session_id` | Nullable until correlated |
| `event_type` | `START` or `STOP` for the current provider |
| `event_timestamp` | Provider `timestamp` when present |
| `received_at` | ORELSE clock |
| `provider_sequence` | Nullable. Stored only if that instance’s configuration says the provider sends one |
| `payload_sha256` | Hash of the canonical JSON body, **computed by ORELSE** |
| `processing_result` | `APPLIED`, `DUPLICATE`, `IGNORED_OUT_OF_ORDER`, `UNMATCHED`, `CONFLICT` |

**Idempotency [DB]:** unique `(cms_provider, cms_instance_code, external_session_id, event_type, payload_sha256)`.  
A duplicate delivery with the same hash is acknowledged and not reapplied.  
If the provider later supplies its own idempotency key, configuration may add that key to the unique tuple; do not invent the field on the current webhook.

**Correlation:** match `external_session_id` to `charging_sessions.cms_session_reference` within the same CMS instance. If remote-start returned a transaction id, store it on the session while status remains `STARTING`.

**Out of order:**

- `STOP` while `STARTING` or `REQUESTED`: do not complete. Record `IGNORED_OUT_OF_ORDER` or `CONFLICT` and leave status unchanged until a valid `START` or a reconciliation decision.
- `START` after `COMPLETED` / `FAILED` / `CANCELLED`: record `DUPLICATE` or `IGNORED_OUT_OF_ORDER`; do not reopen a terminal session.
- `START` while already `IN_PROGRESS` with the same external id: duplicate; no second Finance sync.
- Meter values for a session not yet `IN_PROGRESS`: do not move the session to `IN_PROGRESS` (current meter webhook already ignores non-`IN_PROGRESS`).

#### 5.2.4 Timeouts, unknown state, reconciliation **[SVC][TEST]**

Configurable per `cms_instance_code` (defaults documented, not hardcoded to one utility):

| Setting | Default | Meaning |
| :--- | :--- | :--- |
| `start_confirmation_timeout` | 120s | `STARTING` with no `START` event |
| `stop_confirmation_timeout` | 120s | `STOPPING` with no `STOP` event |

On timeout:

- If configuration includes a **verified** session-status query for that instance, call it once and apply only a mapped terminal or `IN_PROGRESS` result.
- If no such query is configured (the current adapter): do **not** guess. Mark the session `reconciliation_status = UNKNOWN`, keep `STARTING` or `STOPPING`, raise an operator alert, and block a second live session on that connector.
- An operator or scheduled job with `SESSION_RECONCILE` permission may then set `FAILED` or `COMPLETED` only through an **audited reconciliation** record: actor, previous local status, CMS evidence (or “no query available”), resulting status, comment. Terminal guesses without that audit row are forbidden.

**CMS unavailable:** remote-start/stop throws or times out → session `FAILED` if no transaction id was stored; if a transaction id was stored, stay `STARTING` or `STOPPING`, set `UNKNOWN`, and reconcile as above. Connector availability shown to drivers is `UNKNOWN`, not `AVAILABLE`.

#### 5.2.5 Finance synchronization **[SVC][DB][TEST]**

`finance_syncs.session_id` is already unique. Create the Finance outbox row **only on the first transition into `COMPLETED`**. Duplicate `STOP` events and reconciliation retries must not create a second invoice dispatch. The existing `idempotency_key` on `finance_syncs` stays the outbound Finance key. A session that ends `FAILED` or `CANCELLED` does not create a charge sync unless an explicit, already-approved adjustment flow says so (none in Phase 1A).

### 5.2a Nearby station discovery (Phase 1C contract; no PostGIS)

**Current project capability (inspected):** `sites.latitude` and `sites.longitude` are `DECIMAL(10,7)`. `pom.xml` has no PostGIS dependency. Discovery must not add one in Phase 1A or 1C unless a later design revision approves it.

**Query [DB][SVC]:**

1. B-tree indexes on `sites.latitude` and `sites.longitude` (Phase 1C migration, not Phase 1A).  
2. Bounding-box prefilter from the requested point and radius (degrees approximated from km).  
3. Haversine distance in the service or SQL using those columns.  
4. Keep rows with `distance_km <= radiusKm`.

**Limits [API]:** default radius **25 km**; maximum **100 km**. Default page size **20**; maximum **100**. Order by distance ascending, then `station.id` ascending so pages are stable. Invalid radius or page size → 400.

**Filters:** connector type, power type, tariff code, and availability (`AVAILABLE` only, or include occupied). Exclude sites whose status is not publicly chargeable (`ACTIVE` only) and stations/chargers not marked public. Inactive, draft, and decommissioned sites never appear.

**Availability freshness:** each connector status carries `availability_updated_at` (existing `chargers.last_heartbeat_at` or connector update time). If older than configured `availability_stale_after` (default 180s), the API returns availability `STALE` and does not present the connector as freshly `AVAILABLE`. If CMS status cannot be refreshed, return the last stored status with `availabilityConfidence = UNKNOWN` and do not hide the station solely for that reason.

**Start guard [SVC][TEST] (Phase 1C, rule defined now):** `POST /sessions/start` must recheck the connector with a live CMS read **when that CMS instance is configured with a status query**. The current adapter has **no** status-query method; until one is configured, start is allowed only when the last local status is `AVAILABLE` and not stale. A stale or unknown connector cannot be started. Remote-start acceptance still does not set `IN_PROGRESS` (§5.2).

Phase 1A does **not** implement this API. Phase 1C does.

### 5.3 B2C / discovery APIs (Phase 1C)

| Method | Path | Purpose | Auth |
| :--- | :--- | :--- | :--- |
| GET | `/stations/nearby?lat=&lng=&radiusKm=&connectorType=&powerType=&tariffCode=&availability=&page=&size=` | §5.2a: bbox + Haversine, radius default 25 / max 100, page default 20 / max 100 | Authenticated `DRIVER` |
| GET | `/stations/{id}` | Station detail, connectors, availability, tariffs | DRIVER / ops |
| GET | `/stations/{id}/connectors` | Connector status list | |
| GET | `/stations/{id}/tariffs` | Effective CPO `tariff_references` for connectors | |
| POST | `/sessions/start` | Existing — B2C passes connectorId, optional driverVehicleId | SESSION_START |
| POST | `/sessions/{id}/stop` | Existing | SESSION_STOP |
| GET | `/sessions/{id}` | Detail | owner or ops scope |
| GET | `/sessions/{id}/live` | Energy, power, SoC, duration | |
| GET | `/sessions/me/active` | Driver’s active/starting sessions | DRIVER |
| GET | `/sessions/me/history` | Completed history | DRIVER |
| GET | `/sessions/{id}/finance` | Wraps `finance_syncs` + optional Finance query refs | owner / FINANCE_VIEW |
| GET | `/sessions/active` | Operator monitor (existing) | SESSION_VIEW + site scope |

**Live payload fields [API]:** energy_kwh, active_power_kw, duration_seconds, tariff_code, energy_rate, **estimated_amount** (non-binding), connector status, session status.

**Operator monitoring [SVC]:** existing site-scoped filters via `AccessControlService`; SITE_MANAGER / EV_OPERATOR only assigned sites.

### 5.4 Finance boundary

ORELSE shows `finance_syncs.sync_status`, `finance_invoice_ref`, `finance_transaction_ref`, amounts communicated outbound. **No** card/UPI capture, refunds engine, or settlement ledger inside ORELSE beyond triggering Finance APIs / displaying callback status.

### 5.5 Implementation phase for B2C charging

| Slice | Phase | Notes |
| :--- | :--- | :--- |
| Schema: `driver_id` / `driver_vehicle_id` on sessions; drivers/vehicles/favourites | **1A** (schema) / profile APIs thin | |
| CMS transition table, event log, timeouts, reconciliation, no Finance double-sync | **1A** | Correct existing start/stop service; do not add a second session table |
| Discovery API (§5.2a) | **1C** | Indexes, Haversine, stale availability, live recheck before start |
| Driver start/stop UX + live + history + finance refs | **1C** | Reuse session engine |
| Operator monitoring polish | **1B** B2B + existing | |
| Expo mobile charging | **after 1C** | |

**Acceptance:** B2C is incomplete until discovery (§5.2a), CMS-confirmed sessions (§5.2), live metrics, history, and finance status refs ship — not merely profile/favourites.

### 5.6 CMS instance identity and retention (authoritative)

`cms_instance_code` is the stable configured identity of a **CMS account, tenant, or instance**. It is not an organization id and not a charger id.

| Rule | Layer |
| :--- | :--- |
| Uniqueness is `(cms_provider, cms_instance_code, entity_type, external_entity_id)` and `(cms_provider, cms_instance_code, entity_type, internal_entity_id)` | **[DB]** |
| The same external id may exist on two instances | **[DB]** allowed by the key above |
| `organization_id` on the mapping is ownership metadata. The service rejects a mapping whose internal entity is not in that organization | **[SVC][TEST]** |
| `'DEFAULT'` may be used only while backfilling the one existing CMS instance, and only after that instance is verified to be a single account | **[SVC]** |
| Every newly configured instance uses an explicit code. New writes must not use `DEFAULT` | **[SVC][TEST]** |
| `chargers.cms_charger_id` remains the legacy command key for the `DEFAULT` backfill instance. Commands for any other instance resolve the external id from `cms_external_mappings` | **[SVC]** |

#### Archive, do not hard-delete

| Record | Deactivation | Hard delete |
| :--- | :--- | :--- |
| Host, property, application | `status` / `overall_status` to an inactive or `WITHDRAWN` value. Property with a site is not deleted | Forbidden while any site, document, approval history, or connection references it |
| Site, station, charger | `DECOMMISSIONED` or inactive; mapping `status = INACTIVE` | Forbidden when sessions, meter readings, or Finance rows reference the charger/connector |
| CMS mapping | `INACTIVE`. Do not recycle the external id onto another internal entity | No delete while the internal entity has historical sessions |
| Charging session, meter reading, `finance_syncs`, `approval_history`, `audit_logs`, `cms_session_events` | Not applicable | **Never** |
| Document bytes | May be removed after retention by the orphan job only when no active document row needs them | `stored_objects` metadata used by audit stays; byte deletion is a storage operation, not a history wipe |

Foreign keys from sessions, meter readings, finance sync, approval history, and audit references use `ON DELETE RESTRICT` (existing session FKs already restrict charger, connector, and user). Do not add `ON DELETE CASCADE` from those historical tables. Deactivating a driver or host sets status flags and leaves sessions in place (§6).

---

## 6. Driver & fleet integrity

| Topic | Rule | Layer |
| :--- | :--- | :--- |
| `default_vehicle_id` FK | Added in migration **after** `driver_vehicles` exists | **[DB]** |
| Default ∈ same driver | Validate on set | **[SVC][TEST]** |
| `fleet_drivers.driver_id` | Same `user_id` as driver | **[SVC]** + **[DB]** trigger recommended |
| Deactivate user/driver | Soft: `users.enabled=false` / `drivers.status=INACTIVE`; block new sessions | **[SVC]** |
| Delete | **Hard delete discouraged**. Prefer anonymize + INACTIVE. FKs: sessions keep `user_id` RESTRICT historically — do not CASCADE wipe sessions | **[SVC]** |
| History preservation | `charging_sessions`, `meter_readings`, `finance_syncs`, `audit_logs`, `approval_history` retained | **[DB]** ON DELETE RESTRICT/SET NULL choices |
| Fleet driver APIs | Unchanged when `driver_id` null | **[TEST]** regression |

---

## 7. Secure document storage

### 7.1 Upload pipeline **[SVC][API][TEST]**

1. Authz: DOCUMENT_UPLOAD + host/org access to application.  
2. Enforce `APP_STORAGE_MAX_FILE_BYTES`.  
3. Sanitize file name (strip path, control chars; store safe key UUID-based).  
4. **Content sniffing** (magic bytes) must match allow-list — not Content-Type header alone.  
5. Compute SHA-256; store metadata `virus_scan_status=PENDING`.  
6. Persist via StoragePort (LOCAL or S3 private ACL / no public policy).  
7. Enqueue virus scan; on INFECTED → block download, quarantine/delete object per policy.  
8. Download API: access check (host owner, DISCOM officer for assigned DISCOM app, org/CPO with permission) AND `CLEAN`.

### 7.2 Deletion & orphans **[SVC][TEST]**

- Soft-deactivate `host_documents.status=INACTIVE` first.  
- Scheduled job: delete `stored_objects` with no active document refs older than N days; call StoragePort.delete.  
- Never expose raw storage keys to other tenants.

### 7.3 Tests required

- Local adapter put/get/delete.  
- S3-compatible adapter against Testcontainers/LocalStack or mocked SDK.  
- Reject mismatched magic bytes.  
- Reject oversize.  
- Download denied until CLEAN.  
- Cross-host download denied.  
- DISCOM officer can download only assigned DISCOM applications’ docs.

---

## 8. Additional design review findings

| Topic | Finding | Mitigation |
| :--- | :--- | :--- |
| Multi CMS instances | Provider alone insufficient | Add `cms_instance_code` to uniqueness |
| `cms_charger_id` vs mappings | Dual-write + backfill; charger column remains command path | Compatibility tests |
| Approval history tampering | No update API; revoke DB UPDATE/DELETE | Integration test + ops grant |
| Concurrent claim/decide | Conditional updates + versions | Concurrency tests |
| Resource-level RBAC | Permissions alone insufficient | AccessControlService for host/DISCOM/site on every read/write |
| Product coverage | Profile ≠ charging | Phase 1C B2C charging scope explicit |
| Sample DISCOM in Flyway | Pollutes production | Removed from prod migrations (section 9) |
| Status dual-write drift | Two columns on app + site | Single lifecycle service; forbid direct site patch when linked |
| overall APPROVED | Was app-only | **[DB]** CHECK added |

### Risk register

| # | Risk | Status |
| :--- | :--- | :--- |
| 1 | Install/CMS status drift if a writer bypasses `HostSiteLifecycleService` | Open — single service is mandatory |
| 2 | Tariff overlap race if the advisory lock is skipped | Closed in design — §3.4 lock + test |
| 3 | One active application per property depends on terminal statuses `REJECTED` and `WITHDRAWN` | Open — implement those statuses as designed |
| 4 | Circular property↔site FKs need one transaction | Open — convert-to-site TX |
| 5 | Current code marks `IN_PROGRESS` on remote-start accept and `COMPLETED` on remote-stop | Closed in design — §5.2; **code still wrong until Phase 1A** |
| 6 | No CMS session-status query and no provider sequence/idempotency fields | Closed in design — do not invent them; timeout leaves `UNKNOWN` |
| 7 | Duplicate `STOP` could double-bill | Closed in design — one Finance sync on first `COMPLETED` |
| 8 | PostgreSQL DDL may commit before a later statement fails | Closed in design — §9.1 backup and forward-fix |
| 9 | Ambiguous `cms_charger_id` backfill | Closed in design — no guessing; sign-off required |
| 10 | Nearby search without PostGIS returns a misleading distance | Closed in design — bbox + Haversine, Phase 1C |
| 11 | Stale connector shown as available | Closed in design — `STALE` / `UNKNOWN`; start blocked |
| 12 | `DEFAULT` instance code reused for a second CMS account | Closed in design — explicit codes for new instances |
| 13 | Hard delete of sessions, finance rows, or approval history | Closed in design — §5.6 forbid |
| 14 | Dev virus-scan NOOP used in production | Open — `NOOP_DEV` profile only |
| 15 | Legacy sites blocked by the new activation guard | Open — `NOT_APPLICABLE` path required |
| 16 | Live estimate shown as a Finance invoice | Open — label `estimated_amount` non-binding |
| 17 | Prompt lifecycle `UNDER_REVIEW` / `CUSTOMER` / complaints replacing the approved model | Closed in design — §9.2; those items are out of scope |

### 8.1 Scope conflicts closed (approved design wins)

- Approval remains two independent statuses plus a derived `overall_status`. Installation and CMS registration stay separate tracks. There is **no** single sequence `DRAFT → SUBMITTED → UNDER_REVIEW → DOCUMENTS_REQUIRED`.
- Host-facing labels may display those internal statuses. They must not replace the columns.
- DISCOM complaints and complaint history are **not** Phase 1A and are not a new table.
- The driver role name is **`DRIVER`**. Do not add `CUSTOMER`.
- Do not add roles or tables beyond this document. `cms_session_events` is included because §5.2 requires an event log.

---

## 9. Flyway migration sequence (corrected)

| Version | File (proposed) | Contents | Prod-safe? |
| :---: | :--- | :--- | :---: |
| V1–V9 | existing | **Untouched** | ✓ |
| **V10** | `V10__discom_host_core_schema.sql` | discoms, regions, officers, connections, tariff_profiles (versioned), integration_configs, hosts, host_properties + CHECKs/composite uniques | ✓ |
| **V11** | `V11__host_applications_approvals_documents.sql` | applications (incl. overall APPROVED CHECK, partial unique active app), stored_objects, host_documents, approval_tasks (partial unique), approval_history; revoke notes in comments | ✓ |
| **V12** | `V12__site_lifecycle_and_cms_mappings.sql` | ALTER sites (UNIQUE property_id, statuses); cms_external_mappings (+ instance_code); backfill charger mappings from `cms_charger_id` | ✓ |
| **V13** | `V13__drivers_sessions_fleet_link.sql` | drivers, driver_vehicles, default-vehicle FK, favourites; `fleet_drivers.driver_id`; `charging_sessions.driver_id`; append-only `cms_session_events` | ✓ |
| **V14** | `V14__rbac_cpo_host_discom_roles.sql` | Essential system seeds only: roles CPO_ADMIN, HOST, DISCOM_OFFICER; permissions; role_permissions | ✓ |
| ~~V15 sample DISCOMs~~ | **REMOVED from production Flyway** | — | — |

### Dev/test sample data (not production Flyway)

| Mechanism | Purpose |
| :--- | :--- |
| `src/test/resources/db/seed/discom_host_sample.sql` or `@Sql` | Automated tests |
| `application-dev.yml` + optional `data-dev.sql` / profile-gated `DevDataLoader` | Local developer UX |
| Must include ≥2 DISCOMs in **different states** (no single-utility hardcoding) | QA realism |

Production migrations = **schema + essential RBAC/system seeds only**.

`cms_session_events` is added in **V13** with the charging-session compatibility changes. It is an event log, not a second session table.

### 9.1 Mandatory preflight and recovery (before V10–V14 execute)

V1–V9 files are not modified. PostgreSQL DDL is **not** assumed to roll back as one unit. Flyway runs each migration in a transaction when the statement allows it; `CREATE INDEX CONCURRENTLY` and some lock-heavy `ALTER`s are not used in V10–V14 unless a later change explicitly marks that migration non-transactional. Any statement that cannot run inside a transaction is called out in that migration’s recovery note and is not mixed silently with transactional statements.

**Preflight checklist (required, production and any shared database):**

1. Read V1–V9 scripts and compare them to the live catalog (`information_schema` / `pg_catalog`): tables, columns, uniques, and FKs. Stop if the database has drifted from those scripts.
2. Run read-only checks and save the output with the change record:
   - Nulls in columns that new `NOT NULL` or checks will cover (new columns are nullable or defaulted so existing rows survive).
   - Duplicate `chargers.cms_charger_id` (the column is already `UNIQUE`; the check still runs).
   - Null, blank, or whitespace-only `cms_charger_id`.
   - Chargers whose station or site is missing.
   - Session rows whose charger, connector, or user is missing.
   - Status values outside the enums already stored.
3. **CMS backfill:** insert one `cms_external_mappings` row per charger only when `cms_charger_id` is unique and non-blank. **Do not merge, trim-into-match, or guess** which charger owns a duplicated or ambiguous id. Ambiguous rows are listed, left unmapped, and require a named operator sign-off before any manual mapping. V12 fails the migration if the preflight file records unresolved duplicates (expected count is zero because of the existing unique constraint; a non-zero result stops the release).
4. Apply V10–V14 on a PostgreSQL copy restored from a backup of the real data. H2 is not sufficient for partial unique indexes, checks, or advisory locks.
5. Take a verified backup (restore-tested) immediately before production Flyway. Record the backup id.
6. Keep Flyway logs and the preflight output. On failure: stop the application, do not rerun with `outOfOrder` edits to V1–V9, restore the backup if a non-transactional step or a committed earlier version left an incomplete schema, then fix forward with a new migration version. Do not edit a migration that has already been recorded in `flyway_schema_history`.

| Version | If it fails after commit |
| :--- | :--- |
| V10 | Restore backup or forward-fix V16+. New tables only; no existing data rewritten except defaults on new objects |
| V11 | Same. Applications are new tables |
| V12 | Site columns are additive with defaults. Mapping backfill is insert-only. If backfill aborts mid-way inside the transaction, the transaction rolls back. If a future non-transactional index is added, its recovery note must say to drop that index and restore |
| V13 | Additive columns and `cms_session_events`. Session history is not deleted |
| V14 | RBAC inserts use `ON CONFLICT DO NOTHING`. A partial seed is safe to rerun only if the migration did not commit; if it committed, fix forward |

Existing production rows stay. No migration deletes sessions, meter readings, finance syncs, users, sites, or chargers.

---

## 10. Role–permission matrix (unchanged intent; enforcement clarified)

Roles: existing + `CPO_ADMIN`, `HOST`, `DISCOM_OFFICER`. The B2C role remains `DRIVER`. There is no `CUSTOMER` role.  
CPO_ADMIN is independent of ORGANIZATION_ADMIN (no user-administration writes, no role management, no DISCOM approval action).  
`SESSION_RECONCILE` is granted only to `SUPER_ADMIN`, `ORGANIZATION_ADMIN`, and `CPO_ADMIN`, and is the only permission that may close a session left in `UNKNOWN`.

**[SVC]** Every list/get/mutate for hosts, applications, documents, DISCOM apps, sites, sessions applies resource filters — `@PreAuthorize` permission check is necessary but **not sufficient**.

---

## 11. API inventory (updated)

### Preserve existing

All current auth, IAM, sites, chargers, connectors, tariffs, sessions, fleets, vehicles, energy, meter-readings, dashboard, reports, finance, notifications, audit, CMS webhooks, finance webhooks, outbox endpoints.

### Host / DISCOM / approvals / lifecycle

As previously listed, plus:

| Method | Path | Notes |
| :--- | :--- | :--- |
| PATCH | `/host-applications/{id}/installation-status` | Lifecycle service; mirrors site |
| PATCH | `/host-applications/{id}/cms-registration-status` | Lifecycle service; mirrors site |
| POST | `/properties/{id}/convert-to-site` | TX + activation guard; 409 if already converted |
| PATCH | `/sites/{id}` | If status→ACTIVE → same activation guard; reject install/CMS patch when linked |

### B2C charging / discovery (Phase 1C)

See section 5.3.

### Drivers (profile — necessary but incomplete alone)

`/drivers/me`, vehicles, favourites.

### CMS mappings

CRUD with provider + instance_code.

### Documents

Upload multipart; download stream; no public URLs.

---

## 12. Storage architecture (extended)

See section 7. Config via `APP_STORAGE_*`. Virus scan port: `VirusScanPort` with `NoOpCleanVirusScan` **dev-only**.

---

## 13. Frontend architecture

1. B2B extend for DISCOM/approvals/install/CMS.  
2. Host app.  
3. B2C app including **charging**, not only profile.  
4. Phase 1C extract shared packages.  
5. Expo after B2C APIs stable.

---

## 14. Modify vs create inventory

### Database

| Action | Objects |
| :--- | :--- |
| Unchanged | V1–V9 scripts |
| ALTER | `sites` (UNIQUE property_id, lifecycle cols), `fleet_drivers`, `charging_sessions` |
| CREATE | DISCOM/host/approval/document/driver/favourite/cms_mapping tables |
| Seed (prod Flyway) | RBAC only (V14) |
| Seed (dev/test only) | Sample DISCOMs/hosts |

### Backend (when implementation approved)

MODIFY: RoleType, UserPrincipal, AccessControlService, Site*/SiteService, ChargerService (dual-write), FleetDriver*, ChargingSession* (driver link + CMS-confirmed active), Security/config as needed.  
CREATE: discoms, hosts, drivers, documents, discom integration, cms mapping entities, lifecycle service, virus/storage ports, V10–V14 SQL.  
**Not in this revision:** any of the above files.

### Preservation

Legacy ACTIVE sites: `NOT_APPLICABLE` install/CMS; activation guard skip dual-approval. Fleet drivers without `driver_id` unchanged. CMS/Finance adapters remain external. Existing session operator APIs retained.

---

## 15. Implementation phases (updated)

```mermaid
flowchart LR
  P0[Phase 0 design approval] --> P1A[1A schema + host/DISCOM + guards]
  P1A --> P1B[1B B2B + Host UI + lifecycle UX]
  P1A --> P1C[1C B2C discovery + charging + shared packages]
  P1C --> P1D[1D Expo mobile charging]
  P1A --> P2[DISCOM REST adapters]
```

### Phase 0 — Design lock

- [x] Decisions 1–7  
- [x] Integrity / B2C / storage / Flyway corrections in this doc  
- [ ] **Your explicit approval to code Phase 1A**

### Phase 1A — Schema, domain APIs, security, lifecycle core

**Deliver:** V10–V14 after §9.1 preflight; DISCOM/host/approval/document modules; lifecycle service; activation guard; RBAC seeds (`DRIVER` unchanged, no `CUSTOMER`, no complaint module); manual DISCOM adapter; storage and virus ports; CMS mappings with `cms_instance_code`; driver/vehicle links; `cms_session_events`; session service follows §5.2.

**Acceptance**
- [ ] **[DB]** overall `APPROVED` only when both sides are `APPROVED`; one non-terminal application per property; unique `sites.property_id`; one open approval task per type; CMS mapping unique per provider, instance, entity type, and external id; session-event unique on payload hash
- [ ] **[SVC]** Host/property/DISCOM consistency; lifecycle mirror; convert is one transaction; tariff writes take the advisory lock; `DEFAULT` not used for new CMS instances; organization ownership checked on mappings
- [ ] **[TEST]** Remote-start acceptance leaves `STARTING`; remote-stop acceptance leaves `STOPPING`; only a CMS `START` sets `IN_PROGRESS`; only a CMS `STOP` sets `COMPLETED`; duplicate `START`/`STOP` does not create a second `finance_syncs` row; out-of-order `STOP` does not complete a `STARTING` session; timeout without a configured status query leaves `UNKNOWN` and does not guess `IN_PROGRESS` or `COMPLETED`
- [ ] **[TEST]** Two concurrent overlapping tariff inserts: one succeeds, one conflicts
- [ ] **[TEST]** Duplicate or blank `cms_charger_id` is not auto-merged; activation matrix; concurrent approval claim; document download denied until `CLEAN`; legacy `NOT_APPLICABLE` sites still operate
- [ ] **[TEST]** Preflight queries run on PostgreSQL against a copy of existing data before V10–V14 are treated as releasable
- [ ] Existing RBAC, session, and finance tests updated for the new start/stop statuses and still passing
- [ ] No complaint API, no `CUSTOMER` role, no single replacement application-status column

**Not in Phase 1A:** nearby API, B2C charging UI, Host/DISCOM portals, Expo, live DISCOM APIs.  

### Phase 1B — B2B + Host UI

**Deliver:** Approval inbox, install/CMS status UI, convert-to-site, Host portal submit/docs. Operator active-session site restrictions verified in UI.

**Acceptance**
- [ ] E2E manual dual-approval → install → CMS → convert → ACTIVE  
- [ ] Host isolation for documents  
- [ ] Duplicate convert returns 409  

### Phase 1C — B2C charging product + shared packages

**Deliver:** `GET /stations/nearby` per §5.2a (B-tree lat/long indexes, bounding box, Haversine, radius default 25 km and max 100 km, page default 20 and max 100, stable distance then id order, connector/power/tariff/availability filters, inactive sites excluded, stale and unknown availability). Station detail, tariffs, driver history, finance status references, shared packages, B2C web shell. Start rechecks freshness before `POST /sessions/start`.

**Acceptance**
- [ ] No PostGIS dependency added
- [ ] Radius above 100 km or page size above 100 is rejected
- [ ] Inactive and non-public sites are absent
- [ ] A connector with heartbeat older than `availability_stale_after` is `STALE` or `UNKNOWN`, not freshly available
- [ ] CMS refresh failure still returns the station with unknown confidence and does not mark it available
- [ ] Start is rejected when availability is stale or unknown
- [ ] Session is not shown active until the CMS start event (§5.2)
- [ ] Driver history and finance references do not add a payment engine
- [ ] Shared packages used by at least two apps
- [ ] Profile and favourites alone are not “B2C complete”  

### Phase 1D — Mobile

Expo app: discovery, start/stop, live, history (after 1C APIs stable).

### Phase 2+

Live CMS/Finance; DISCOM REST adapters; advanced reconciliation.

---

## 16. Environment variables

| Variable | Purpose |
| :--- | :--- |
| Datasource + JWT + CORS | as before |
| CMS / Finance integration | as before |
| `APP_STORAGE_PROVIDER` / `LOCAL_ROOT` / `S3_*` / `MAX_FILE_BYTES` | Storage |
| `APP_STORAGE_ALLOWED_CONTENT_TYPES` | Allow-list |
| `APP_VIRUS_SCAN_MODE` | `NOOP_DEV` \| `ENABLED` |
| `APP_DISCOM_DEFAULT_ADAPTER` | `MANUAL` |
| `VITE_API_BASE_URL` | Frontends |

---

## 17. Change log

Earlier revisions remain in git history. This revision adds:

1. §5.2 full session transition table, deduplication, timeouts, unknown state, audited reconciliation, and single Finance sync. Provider sequence numbers and session-status queries are requirements, not current webhook fields.
2. §5.2a nearby discovery on existing decimal coordinates: B-tree, bounding box, Haversine, radius and page limits, stale CMS availability. Implementation stays Phase 1C.
3. §5.6 `cms_instance_code` as a CMS account/tenant/instance; archive rules; no hard delete of operational history.
4. §9.1 V1–V9 inspection, V10–V14 preflight, no guessed CMS backfill, backup, and non-automatic DDL rollback.
5. §8.1 scope lock: dual approval, no complaint module, role `DRIVER`.
6. Phase 1A and Phase 1C acceptance criteria updated to match.

---

## 18. Stop — wait for implementation approval

**No application code was changed in this revision.**  
**No Flyway migration files were created.**  
**No database schema was changed.**  
**Phase 1A has not started.**

Please review and explicitly approve implementation before Phase 1A begins.
