# ORELSE EV Mobility — Validated Technical Design v3

Status: **DESIGN FOR APPROVAL** · 2026-12-14 · Supersedes Blueprint v2 (`docs/BLUEPRINT_V2.md`).
No project files, database or dependencies were touched while preparing this document.

Basis: a direct inspection of the code. The backend is Spring Boot 3.3.5 / Java 21 with PostgreSQL and Flyway V1–V9. The frontend is React 18 + Vite + Tailwind, as a single SPA. The CMS and Finance integrations are **ports plus mock adapters only**, and no real API specification exists in the repo.

---

## 0. Critical self-review of Blueprint v2: corrections made here

| # | v2 issue | Correction in v3 |
|---|---|---|
| 1 | Connector availability came only from `connectors.current_status`, with no notion of freshness. | Availability is **derived** from status, charger connectivity and status age. New states STALE and UNKNOWN (§5). |
| 2 | One `cms_charger_id` column was treated as the only CMS mapping. A host charger may be registered in CMS before it is linked to ORELSE. | Add `cms_registrations`, an explicit mapping and registration lifecycle separate from installation (§3, §8). |
| 3 | Host activation was described as "create or link a site". The 1:1 rule was not enforced. | `sites.host_property_id` UNIQUE, plus an activation guard in one service under a pessimistic lock (§3). |
| 4 | A generic "workflow engine" was proposed. That is a risk of over-engineering. | Use a small **state-transition table per aggregate** (`StateMachine<S,E>` helper) plus a shared `workflow_history` table. There is no BPMN engine and no new dependency. |
| 5 | The DISCOM tariff was proposed as free text. | Versioned `discom_tariff_profiles` with effective dates and JSONB component structure. It is reference only and never used to bill drivers (§4). |
| 6 | The ORELSE estimate and the Finance amount could both appear as "amount". | Three named fields with separate owners: `estimated_amount` (ORELSE), `submitted_usage` (ORELSE → Finance), `final_amount` (Finance). The UI labels are fixed (§7). |
| 7 | `finance_syncs.total_amount_billed` was NOT NULL and computed by ORELSE. | It is renamed in meaning only (column kept) to the submitted estimate. The new nullable `final_amount` comes only from Finance. |
| 8 | Refunds (`FinanceService.processRefund`) were noted but kept in ORELSE. | **Duplicate responsibility.** Deprecate the endpoint and route refunds to Finance (Decision D4). |
| 9 | The driver `users` row and the fleet `fleet_drivers` row could duplicate a person. | One `users` row per person. `fleet_drivers` stays a link table, and there is no separate drivers table. A `driver_profiles` 1:1 extension holds B2C preferences only. |
| 10 | The idTag sent to CMS was `user.getId().toString()`. That leaks an internal id and assumes a format. | `driver_auth_tokens` (app token or RFID) mapped to a CMS idTag, with the format to be confirmed (D2). |

---

## 1. Requirement traceability

| # | Requirement | Backend module | Frontend experience | DB entities | APIs | Dependencies |
|---|---|---|---|---|---|---|
| 1 | Light theme | — | Shared design tokens, all portals | (`user_preferences.theme` later) | `PUT /me/preferences` (Phase T2) | None |
| 2 | Multi-DISCOM management | `discom` | B2B › DISCOM admin; DISCOM portal | discoms, discom_regions, discom_region_pincodes, discom_officers, discom_integration_configs | `/discoms/**` | Org type DISCOM, roles |
| 3 | Become a Host | `host` | Public landing + Host portal | host_profiles, host_properties, documents | `/host/**`, `/auth/register/host` | documents, storage |
| 4 | Independent ORELSE / DISCOM approvals | `host` + `discom` | Host portal timeline; admin review; DISCOM inbox | host_applications, approval_steps, discom_requests, workflow_history | `/admin/host-applications/{id}/approvals/*`, `/discom-requests/{id}/transitions` | DISCOM module |
| 5 | Installation and CMS registration tracking | `host` + `integration.cms` | Admin onboarding board; host progress | onboarding_milestones, cms_registrations, chargers | `/admin/host-applications/{id}/milestones/*`, `/cms-registrations/**` | CMS heartbeat |
| 6 | Driver registration and vehicles | `auth`, `driver`, `vehicles` | B2C onboarding | users (user_type=DRIVER), driver_profiles, vehicles (+owner), vehicle_models | `/auth/register/driver`, `/driver/vehicles/**`, `/vehicle-models` | OTP (D6) |
| 7 | Nearby discovery | `discovery` | B2C map + list | sites, stations, chargers, connectors, `station_search_view` | `GET /public/stations` | Maps tiles (D7) |
| 8 | Connector, power, tariff and availability filters | `discovery` | Filter sheet | connectors, tariff_references | Query params | Availability derivation |
| 9 | Navigation | — (deep link) | "Navigate" button | sites.lat/lng | — | Google/Apple Maps app URL scheme |
| 10 | Start/stop through CMS | `sessions` (SessionLifecycleService) + `integration.cms` | B2C charge flow; operator actions | charging_sessions, session_commands, session_status_history | `/driver/sessions`, `/operations/sessions/{id}/stop` | **CMS API (D1)** |
| 11 | Live monitoring | `sessions`, `meterreadings`, `notifications` (SSE) | B2C live screen; operator drawer | meter_readings, charging_sessions live columns | SSE `/driver/sessions/{id}/stream`, `/operations/live/stream` | CMS meter values |
| 12 | Operator dashboard | `dashboard` → `operations` | B2B live ops | read views | `/operations/live/**` | Scope resolver |
| 13 | Energy and estimated amounts | `sessions` (estimator) | B2C + B2B | charging_sessions.estimated_amount, tariff_snapshot | in session DTOs | Tariff refs |
| 14 | Final amount, invoice and payment status | `finance` (status mirror) + outbox | B2C receipt; B2B finance panel | finance_syncs, integration_outbox, inbound_events | `/finance/session/{id}`; Finance webhook | **Finance API (D3)** |
| 15 | RBAC for all roles | `security`, `auth` | Route guards | roles, permissions, scope tables | `/roles/**` | — |
| 16 | Responsive B2B / Host / B2C | — | Three layouts in one SPA | — | — | Tokens |
| 17 | Future mobile apps | All (stateless REST, versioned) | — | refresh_tokens, device_tokens (later) | `/api/v1` + OpenAPI | Push provider (later) |

Coverage result: **all 17 requirements are mapped.** Requirements 10, 11 and 14 cannot go live without D1 and D3. They are built and verified against the mock adapters and contract tests first.

---

## 2. System boundaries and ownership

```mermaid
flowchart TB
  subgraph ORELSE["ORELSE backend (system of record: operations)"]
    OPS[Orgs, users, roles · Hosts, properties, applications · Sites, stations, chargers, connectors · Drivers, vehicles · Sessions, telemetry · DISCOM records (as recorded by ORELSE) · Integration records]
  end
  CMS["Existing CMS (system of record: charger state & OCPP)"]
  FIN["Existing Finance (system of record: money)"]
  DSC["DISCOM systems (system of record: utility connection/approval)"]
  MAP["Maps provider (tiles, geocoding only)"]
  ORELSE -- commands via CmsClient port --> CMS
  CMS -- signed events: status, meter, session start/stop --> ORELSE
  ORELSE -- usage records via outbox --> FIN
  FIN -- invoice/payment status events --> ORELSE
  ORELSE <-- adapter: manual / document / authorized API --> DSC
  ORELSE -. station coordinates never come from .-> MAP
```

| Data | Owner | ORELSE holds |
|---|---|---|
| Connector physical state, transaction ids, OCPP | CMS | A **cached projection** with a timestamp |
| Session operational facts (start/stop times, kWh) | CMS measures, ORELSE records | The authoritative operational session record |
| Price shown during charging | ORELSE (estimate from tariff_references) | estimated_amount, labelled as an estimate |
| Invoice, final amount, payment, refunds, settlement, host payouts | Finance | A status mirror only |
| DISCOM approval decision | DISCOM | Recorded outcome plus evidence document (manual) or adapter response |
| Station inventory and location | ORELSE | Full. Maps only render it. |

**Conflicts found in the current code:**
1. `ChargingSessionServiceImpl` sets connector status to CHARGING/AVAILABLE itself. **Conflict with CMS ownership.** Remove it.
2. `FinanceServiceImpl.processRefund` is a refund in ORELSE. **Duplicate.** Deprecate it.
3. `finance_syncs.total_amount_billed` is computed by ORELSE and labelled "billed". **Overlaps Finance.** Reinterpret it as submitted usage.
4. `FinanceSync` `BillingStatus` mixes invoice and payment (`INVOICED`, `PAID`, `SYNCED`). Split it into `sync_status`, `invoice_status` and `payment_status`.
5. `ConnectorController PATCH /{id}/status` lets users overwrite CMS-owned state. Restrict it to SUPER_ADMIN for maintenance overrides with a mandatory audit reason, or turn it into an "out of service" flag that ORELSE owns (`connectors.ops_blocked`).

---

## 3. Host workflow

### 3.1 Relationships
```
users (HOST) 1─1 host_profiles 1─* host_properties 1─* host_applications (≤1 non-terminal per property)
host_properties 0..1─1 sites   (sites.host_property_id UNIQUE)
host_applications 1─2 approval_steps (ORELSE, DISCOM)  1─* onboarding_milestones
approval_steps[DISCOM] 0..1─1 discom_requests
sites ─* stations ─* chargers 1─0..1 cms_registrations
```

### 3.2 Lifecycle
```mermaid
stateDiagram-v2
  [*] --> DRAFT
  DRAFT --> SUBMITTED: host submits (mandatory docs present)
  SUBMITTED --> UNDER_REVIEW: ORELSE reviewer picks up
  UNDER_REVIEW --> INFO_REQUESTED: either track requests info
  INFO_REQUESTED --> UNDER_REVIEW: host responds
  UNDER_REVIEW --> APPROVED_FOR_INSTALLATION: ORELSE=APPROVED AND DISCOM=APPROVED
  UNDER_REVIEW --> REJECTED: ORELSE=REJECTED OR DISCOM=REJECTED(final)
  DRAFT --> WITHDRAWN
  SUBMITTED --> WITHDRAWN
  UNDER_REVIEW --> WITHDRAWN
  INFO_REQUESTED --> WITHDRAWN
  APPROVED_FOR_INSTALLATION --> INSTALLATION_IN_PROGRESS: inspection DONE + agreement signed
  INSTALLATION_IN_PROGRESS --> READY_FOR_ACTIVATION: install DONE + CMS registration VERIFIED
  READY_FOR_ACTIVATION --> ACTIVE: CPO_ADMIN activates (guard passes)
  APPROVED_FOR_INSTALLATION --> CANCELLED: ORELSE cancels (reason)
  INSTALLATION_IN_PROGRESS --> CANCELLED
  REJECTED --> [*]
  WITHDRAWN --> [*]
  CANCELLED --> [*]
  ACTIVE --> [*]
```

**Independent tracks** (each in `approval_steps` with its own status, decider, timestamps and comments):
- ORELSE_REVIEW: `PENDING → IN_REVIEW → INFO_REQUESTED ⇄ IN_REVIEW → APPROVED | REJECTED`
- DISCOM_APPROVAL: `NOT_STARTED → SUBMITTED → (mirrors discom_request) → APPROVED | REJECTED | NOT_REQUIRED*`
  - *`NOT_REQUIRED` is allowed only when an existing electricity connection already has adequate sanctioned load. It must be recorded by an ORELSE admin with a reason and evidence document, and it is never automatic.
- The two tracks can run **in parallel**. Neither one changes the other. Only the application-level aggregate rule reads both.

**Milestones** (`onboarding_milestones`, each with `NOT_STARTED | IN_PROGRESS | DONE | BLOCKED | WAIVED(admin+reason)`):
DOCUMENT_VERIFICATION, SITE_INSPECTION, COMMERCIAL_AGREEMENT, INSTALLATION, CMS_REGISTRATION, COMMISSIONING_TEST. The required set is configurable per property type through `host_requirement_templates`.

**CMS registration is a separate entity** (`cms_registrations`: `REQUESTED → REGISTERED_IN_CMS → HEARTBEAT_VERIFIED → LINKED`). INSTALLATION DONE does not imply CMS VERIFIED.

### 3.3 Activation guard: `HostActivationService.activate(applicationId)`
Single transaction, `SELECT … FOR UPDATE` on the application and property:
1. Application status = READY_FOR_ACTIVATION.
2. Both approval steps are APPROVED (or DISCOM = NOT_REQUIRED with evidence).
3. Every mandatory milestone is DONE or WAIVED.
4. At least one charger has a cms_registration of HEARTBEAT_VERIFIED within the last N minutes.
5. Every connector has an active tariff.
6. `host_properties.site_id IS NULL` **or** the existing site is in COMMISSIONING. The DB `UNIQUE(sites.host_property_id)` is the backstop against duplicate conversion.

On success: the site becomes ACTIVE with `is_public=true`. The application and property become ACTIVE. Then audit, notification, and history row.

### 3.4 Rejection, withdrawal and resubmission
- **REJECTED / WITHDRAWN / CANCELLED** are terminal. The property is kept and its documents stay readable. Nothing is deleted.
- **Resubmission** creates a *new* application row with `previous_application_id`. It can copy documents that are still valid (by reference, never duplicating files). An approval from the old application never carries over. A DISCOM approval can be **linked** again only if the DISCOM request record is itself still valid (expiry date on the discom_request).
- A unique partial index `host_applications(property_id) WHERE status NOT IN (terminal)` enforces one open application per property.
- If a site was created in COMMISSIONING and the application is cancelled, the site moves to DECOMMISSIONED. It is never deleted.

**Enforcer:** `HostApplicationService` (transitions and track updates, via a transition table) plus `HostActivationService` (the guard). Controllers never set status directly.

---

## 4. DISCOM architecture

### 4.1 Data
- `discoms`: code (UNIQUE), name, state_code, legal name, status, contact, website, `organization_id` (org_type=DISCOM).
- `discom_regions`: hierarchical (`parent_id`, `level`: ZONE/CIRCLE/DIVISION/SUBDIVISION, code UNIQUE per DISCOM). `discom_region_pincodes` (region_id, pincode) is used to auto-route host applications.
- `discom_officers`: user_id, discom_id, designation, active. `discom_officer_regions` (officer, region) defines scope (a region includes its descendants).
- `electricity_connections`: discom_id, region_id, consumer_number (UNIQUE per DISCOM), connection_type (config code), consumer_category_code (config code), supply_voltage_kv, sanctioned_load_kw / contract_demand_kva, phase, status, applied/energized dates, site_id or host_property_id (CHECK: exactly one may be set).
- `utility_meters`: connection_id, meter_number (UNIQUE per DISCOM), meter_type, CT/PT ratio, multiplying factor, installed/removed dates.
- `utility_meter_readings`: meter_id, reading_at, kwh / kvah / kvarh, max demand, source (MANUAL/CSV/API/BILL), verified flag, UNIQUE(meter_id, reading_at, source).
- `discom_tariff_profiles`: discom_id, category_code, `effective_from`, `effective_to`, `components` JSONB (energy charges, fixed/demand charges, ToD slots, duties as entered), source document, approved_by. An exclusion constraint prevents overlapping effective ranges for the same discom and category. **This is reference data for cost reporting only.**
- `discom_requests`: type, connection or property, region, status, external_reference, submitted_at, sla_due_at, decision, decision_doc, expiry_date.
- `discom_config_codes`: (discom_id, code_type, code, label, active). This holds each DISCOM's own connection types, categories, request types and document checklists, so **no state rule is hard-coded.**

### 4.2 Request workflow
`DRAFT → SUBMITTED → ACKNOWLEDGED → UNDER_REVIEW ⇄ INFO_REQUESTED → APPROVED | REJECTED → CLOSED` (and `CANCELLED`). Each DISCOM may switch states on or off through `discom_integration_configs.workflow_overrides`, but the state set is fixed in code.

### 4.3 Adapters
```
DiscomAdapter (SPI): submitRequest, fetchStatus, fetchMeterReadings, capabilities()
 ├─ ManualDiscomAdapter        (default; DISCOM officers or ORELSE staff record actions in the portal)
 ├─ DocumentDiscomAdapter      (generates a submission pack PDF/ZIP; records the offline reference number)
 └─ <Discom>RestAdapter        (only when official docs + credentials exist)
DiscomAdapterRegistry → chooses an adapter by discom_integration_configs.adapter_type
```
- **Credentials:** `discom_integration_configs.credential_ref` points to an environment or secret-manager key (D11). Secrets are never stored in the DB or logs. Rotation timestamps are kept.
- **Calls** go through the outbox (`destination=DISCOM:<code>`) with retry and exponential backoff, a DEAD status, `integration_errors` rows and an admin retry UI.
- **Inbound:** webhook `/integration/discom/{code}/events` (HMAC per config) or a scheduled poller (`poll_interval`). Both dedupe through `inbound_events`.
- `capabilities()` drives the UI. For example, if a DISCOM has no API, the "Sync now" button is hidden and the manual decision form is shown.

---

## 5. B2C station discovery

### 5.1 Availability model (computed per connector, in one place: `AvailabilityResolver`)
| Display state | Rule |
|---|---|
| AVAILABLE | connector status AVAILABLE, charger ONLINE, status age ≤ T_fresh (default 5 min, configurable), not ops_blocked |
| OCCUPIED | status in PREPARING, CHARGING, SUSPENDED_EV, SUSPENDED_EVSE, FINISHING, RESERVED, or an active ORELSE session exists |
| FAULTED | connector FAULTED or charger FAULTED |
| OFFLINE | charger OFFLINE (heartbeat older than T_offline) |
| UNAVAILABLE | connector UNAVAILABLE or ops_blocked (maintenance) |
| STALE | the last status was AVAILABLE but its age > T_fresh while the charger is not yet OFFLINE. Shown as "Last seen available hh:mm" and **never as available**. |
| UNKNOWN | no status ever received, or the CMS link is down (global `cms_link_health` = DOWN). Every station shows "Live status unavailable". |

The station summary shows counts by state. The "available only" filter matches **only AVAILABLE**.

### 5.2 How availability gets updated
CMS status-notification webhook → verify signature → dedupe → `connectors.current_status` and `cms_status_at` updated only if the event timestamp is newer than the stored one → publish an internal event → SSE fan-out to subscribers of that station. The heartbeat scheduler (existing `ChargerHeartbeatScheduler`) marks a charger OFFLINE. `cms_link_health` tracks the last inbound event and the last successful outbound call across the whole CMS. If D1 provides a status query API, a reconciliation poll runs every 5 minutes.

### 5.3 API
`GET /api/v1/public/stations?lat=&lng=&radiusKm=10&connectorTypes=CCS2,TYPE2&minPowerKw=&maxPowerKw=&powerType=DC&availableOnly=&maxPricePerKwh=&page=0&size=20`
- `radiusKm` defaults to 10, max 50 (server-enforced). Page size max 50. Results are sorted by distance.
- Distance: a bounding-box prefilter on an indexed `(latitude, longitude)`, then haversine in SQL. With PostGIS (D8) it becomes `geography` + `ST_DWithin` + a GiST index. Same API either way.
- Response item: stationId, siteName, address, lat, lng, distanceKm, connectorSummary[{type, maxKw, counts by state}], priceFromPerKwh, currency, amenities, openNow, statusFreshness {asOf, live:boolean}.
- `GET /public/stations/{id}`: site, stations, chargers, connectors with display state, `statusAsOf`, tariff (rate, idle fee, grace, "taxes as applicable" note text from config), hours, amenities, photos.
- Public endpoints are anonymous, rate-limited, and return only `is_public` ACTIVE sites. Logged-in drivers get compatibility flags against their selected vehicle.
- **Location privacy:** the driver's coordinates are used per request and never stored. Logs round them to 2 decimals.

### 5.4 Map and navigation
The map draws ORELSE results as markers, clustered at low zoom. Tiles and geocoding come from the provider (D7). Navigation uses a deep link (`https://www.google.com/maps/dir/?api=1&destination=lat,lng` / `maps://?daddr=`), which costs nothing and has no API key. In the future native app, the same link opens the OS intent.

---

## 6. Charging session flow

### 6.1 Sequence
```mermaid
sequenceDiagram
  actor D as Driver app
  participant API as ORELSE API
  participant SL as SessionLifecycleService
  participant DB as PostgreSQL
  participant CMS as Existing CMS
  participant OB as Outbox relay
  participant FIN as Finance
  D->>API: POST /driver/sessions {connectorId, vehicleId} Idempotency-Key: K
  API->>SL: requestStart
  SL->>DB: idempotency lookup K (return existing if found)
  SL->>DB: validate driver/vehicle/connector compat, payment readiness (D3)
  SL->>DB: AvailabilityResolver = AVAILABLE? (fresh) else 409
  SL->>DB: lock connector row; partial unique idx: no open session on connector
  SL->>DB: insert session REQUESTED + session_command(START, PENDING)
  SL->>CMS: remoteStart(cmsChargerId, connectorIdx, idTag)  [timeout 10s]
  alt rejected / error
    CMS-->>SL: Rejected
    SL->>DB: session FAILED(reason=CMD_REJECTED)
    API-->>D: 409/502 with reason
  else accepted
    CMS-->>SL: Accepted (+cmsCommandId?)
    SL->>DB: session START_PENDING, start_requested_at
    API-->>D: 202 {sessionId, status:START_PENDING}
  end
  D->>API: SSE /driver/sessions/{id}/stream
  CMS->>API: webhook session-event START {txId, meterStart, ts, eventId}
  API->>DB: inbound_events insert (dup → 200 no-op)
  API->>SL: onStartConfirmed
  SL->>DB: IN_PROGRESS, cms_transaction_id, start_confirmed_at, tariff_snapshot
  SL-->>D: SSE status=IN_PROGRESS
  loop every meter interval
    CMS->>API: meter-values {txId, kWh, kW, soc, ts}
    API->>DB: dedupe, insert meter_reading if ts newer; update live cols + estimated_amount
    API-->>D: SSE live update
  end
  D->>API: POST /driver/sessions/{id}/stop  Idempotency-Key
  SL->>CMS: remoteStop(txId)
  SL->>DB: STOP_PENDING
  CMS->>API: session-event STOP {txId, meterStop, ts, reason}
  API->>SL: onStopConfirmed
  SL->>DB: tx: COMPLETED, energy=meterStop-meterStart, finance_syncs PENDING + outbox USAGE_READY
  SL-->>D: SSE COMPLETED (final energy; amount = estimate, invoice pending)
  OB->>FIN: POST usage (idempotency SESSION-{id})
  FIN-->>OB: 2xx {financeRef}
  OB->>DB: sync_status=SUBMITTED
  FIN->>API: webhook invoice/payment status
  API->>DB: finance_syncs invoice_status/payment_status/final_amount
  API-->>D: push/SSE receipt ready
```

### 6.2 Session states (replaces the current enum, adding values without removing old ones)
`REQUESTED, START_PENDING, IN_PROGRESS, STOP_PENDING, COMPLETED, FAILED, CANCELLED, NEEDS_RECONCILIATION`.
Legacy `STARTING`→START_PENDING and `STOPPING`→STOP_PENDING, mapped through a data migration (the old enum values stay readable).

### 6.3 Failure handling
| Case | Handling |
|---|---|
| Duplicate start/stop request | `Idempotency-Key` stored in `idempotency_keys(key, user_id, endpoint, response_hash, expires)`. Same key returns the same response. A partial unique index on `charging_sessions(connector_id) WHERE status IN (REQUESTED, START_PENDING, IN_PROGRESS, STOP_PENDING)` also applies. Same for one open session per driver (configurable). |
| Duplicate CMS webhook | `inbound_events UNIQUE(source, external_event_id)`. If CMS has no event id (D1), use a hash of (type, txId, ts, payload). |
| Missing START event | Scheduler: START_PENDING older than T_start (default 120 s) → query CMS if possible → else FAILED(START_TIMEOUT), driver notified "Charging did not start". A late START that arrives afterwards **revives** the session to IN_PROGRESS and raises an alert. |
| Missing STOP event | STOP_PENDING older than T_stop (5 min) → query CMS → else NEEDS_RECONCILIATION (no billing yet), plus an operator alert. |
| Command timeout (HTTP) | The outcome is unknown, so status stays REQUESTED with command=UNKNOWN. Reconciliation follows. Never assume success. A retry reuses the same CMS command id if CMS supports it. |
| Command failed / rejected | FAILED with the reason code. The connector is untouched. |
| Unknown charger state | AvailabilityResolver ≠ AVAILABLE → start is blocked with an explanatory message (STALE/UNKNOWN). |
| Out-of-order events | Each update checks event `ts` against the stored `last_event_at`. Meter readings are accepted if the ts is new (stored) but only advance live values when the ts is newer. A STOP before START (both arrive) is applied in logical order: the STOP is held until START is recorded, or until 60 s pass and the session moves to NEEDS_RECONCILIATION. |
| Session started locally (RFID / plug-and-charge) | START for an unknown txId creates a session with `initiated_by=CMS_LOCAL`, resolving the user by idTag. An unmatched idTag gets a system "unidentified" user and goes to reconciliation. |
| Stuck IN_PROGRESS | No meter values for T_silent (15 min) → flag `telemetry_stale`. If the charger is OFFLINE for more than X → NEEDS_RECONCILIATION. |
| CMS reconciliation | Nightly job plus on demand: compare ORELSE open sessions with the CMS transaction list (if the API exists, D1). Otherwise an operator resolves through a reconciliation screen with an audit trail. |
| Finance sync failure | Outbox retry with backoff (1m, 5m, 15m, 1h, 6h), then DEAD, an integration_error and an alert. The admin can retry. Finance sees the idempotency key, so there is no double-billing. The daily report lists COMPLETED sessions not acknowledged within 24 h. |

**Enforcer:** `SessionLifecycleService` is the only class allowed to change `charging_sessions.status`. An ArchUnit test enforces this.

---

## 7. Operator dashboard

| Widget | Source | Freshness |
|---|---|---|
| Active session count, active kW, active kWh, estimated active ₹ | charging_sessions open states + live columns | **Live** (SSE push on change, 10 s fallback poll) |
| Chargers total / available / occupied / offline / faulted / stale / unknown | AvailabilityResolver aggregates | Live (SSE on status events) |
| Active session table (id, station, charger, connector, driver/vehicle masked by role, start, duration (computed client-side), kWh, kW, estimated ₹, status, telemetry_stale flag) | Same | Live |
| Today's completed sessions: energy, **submitted usage ₹**, **final invoiced ₹**, invoice status, payment status, sync status | charging_sessions + finance_syncs | Periodic (60 s) |
| Trends, utilization, revenue reports | Aggregates | Historical (on demand, cached 5 min) |

**Amount labelling:** "Estimated (live)" is grey with an info tooltip. "Submitted to Finance" is neutral. "Invoiced (Finance)" is the primary style. "Collected" appears **only** when payment_status = PAID, as reported by Finance. KPI cards never add estimates and invoiced amounts together.

**Scope:** every query goes through `ScopeResolver.allowedSiteIds(principal)`. The SSE stream filters events per subscriber by the same set. Super admin can choose an organization. All others are restricted to their own.

---

## 8. Database architecture

Legend: **E** = exists (keep), **E+** = exists, additive change, **N** = new. Every table has a UUID PK `id`, `created_at`, `updated_at` and `version`, unless noted. Owner = module.

### 8.1 Identity and access
| Table | St | Purpose | Key columns | FKs | Unique / indexes | Owner |
|---|---|---|---|---|---|---|
| organizations | E+ | Tenants | org_code, name, **org_type** (PLATFORM/CPO/HOST_BUSINESS/DISCOM/FLEET), status, **gstin**, **parent_org_id** | parent_org_id→organizations | org_code UQ; idx org_type | auth |
| users | E+ | All people | email, phone, password_hash, full_name, organization_id, **user_type** (STAFF/DRIVER/HOST/DISCOM), **email_verified_at**, **phone_verified_at**, enabled, status | organization_id | email UQ; **phone UQ (partial, not null)** | auth |
| roles, permissions, user_roles, role_permissions | E | RBAC | — | — | existing UQs | auth |
| user_site_access, user_fleet_access | E | Site/fleet scope | — | — | (user, site) UQ | auth |
| refresh_tokens | N | Revocable refresh tokens for web and mobile | user_id, token_hash, device_label, expires_at, revoked_at | users | token_hash UQ; idx user | auth |
| idempotency_keys | N | Request idempotency | key, user_id, endpoint, response_status, response_body_hash, expires_at | users | (user_id, key) UQ; idx expires | common |
| audit_logs | E | Audit | (existing) | — | existing idx | audit |

### 8.2 Infrastructure
| Table | St | Key changes / columns | Unique / indexes |
|---|---|---|---|
| sites | E+ | + host_property_id, is_public, opening_hours JSONB, amenities JSONB, photos (document refs), commissioned_at, status adds COMMISSIONING | **host_property_id UQ**; idx (latitude, longitude); idx (is_public, status) |
| stations | E | (add a controller only) | station_code UQ |
| chargers | E+ | + cms_registration_status mirror (denormalized), ops_blocked | cms_charger_id UQ (exists) |
| cms_registrations | N | charger_id, cms_charger_id, ocpp_identity, requested_at, registered_at, first_heartbeat_at, status, verified_by | charger_id UQ; cms_charger_id UQ |
| connectors | E+ | + cms_status_at, ops_blocked, ops_block_reason | (charger_id, connector_index) UQ (exists) |
| tariff_references | E | Driver-facing price for estimates | tariff_code UQ |
| cms_link_health | N (single row or key-value) | last_inbound_at, last_outbound_ok_at, state | — |

### 8.3 Sessions and telemetry
| Table | St | Columns / changes | Unique / indexes |
|---|---|---|---|
| charging_sessions | E+ | keep `cms_session_reference` as **the CMS transaction id** (no new column, avoiding duplication). + initiated_by, start_requested_at, start_confirmed_at, stop_requested_at, stop_confirmed_at, last_event_at, live_power_kw, live_energy_kwh, estimated_amount, tariff_snapshot JSONB, telemetry_stale, failure_reason | existing UQs; **partial UQ(connector_id) WHERE open**; idx (status, start_time); idx (charger_id, status) |
| session_commands | N | session_id, type (START/STOP/UNLOCK/RESET), cms_command_id, status (PENDING/ACCEPTED/REJECTED/TIMEOUT/UNKNOWN), requested_by, sent_at, response_at, response_payload | idx session; UQ(cms_command_id) partial |
| session_status_history | N | session_id, from, to, cause (DRIVER/OPERATOR/CMS_EVENT/SCHEDULER), event_id, at | idx (session_id, at) |
| meter_readings | E+ | + source_event_id. Monthly partitioning later (Phase 9). | **UQ(session_id, recorded_at)** to deduplicate (verify existing data first) |
| inbound_events | N | source (CMS/FINANCE/DISCOM:x), external_event_id, payload_hash, received_at, processed_at, status, error | **UQ(source, external_event_id)** |
| integration_outbox | E+ | + idempotency_key UQ, last_error, status adds DEAD; destination already exists | existing idx |
| integration_errors | E | — | — |

There is **no second sessions table.** B2C, fleet, operator and CMS-local sessions all live in `charging_sessions`, distinguished by `auth_method` and `initiated_by`.

### 8.4 Finance mirror
| finance_syncs | E+ | Keep: session_id UQ, idempotency_key UQ, finance_transaction_ref, finance_invoice_ref, total_amount_billed (**meaning: submitted usage amount**). Add: submitted_energy_kwh, **final_amount (nullable, Finance-sourced)**, invoice_status, payment_status, finance_last_event_at. `sync_status` is limited to PENDING/SUBMITTED/ACKNOWLEDGED/FAILED/DEAD. Old BillingStatus values are migrated: INVOICED→sync ACK + invoice ISSUED, PAID→payment PAID, REFUNDED→payment REFUNDED. |

### 8.5 Drivers and vehicles
| Table | St | Purpose / columns | Unique / indexes |
|---|---|---|---|
| driver_profiles | N | 1:1 users: default_vehicle_id, preferred_connectors, marketing_consent, location_consent_at, finance_customer_ref | user_id UQ |
| driver_auth_tokens | N | user_id, token_type (APP/RFID), cms_id_tag, status | cms_id_tag UQ |
| vehicle_models | N | make, model, variant, battery_kwh, ac_max_kw, dc_max_kw, connector_types | (make, model, variant) UQ |
| vehicles | E+ | + owner_user_id, vehicle_model_id; VIN made optional for B2C. Change `vin NOT NULL UNIQUE` to nullable unique; license_plate stays UQ. | idx owner_user_id |
| driver_favourites | N | user_id, site_id | (user_id, site_id) UQ |
| fleets, fleet_vehicles, fleet_drivers | E / E+ | fleet_vehicles: replace UQ(vehicle_id, is_active) with partial UQ(vehicle_id) WHERE is_active | — |

### 8.6 Host
| Table | St | Columns | Unique / indexes |
|---|---|---|---|
| host_profiles | N | user_id, organization_id (business), host_type (INDIVIDUAL/BUSINESS), legal_name, gstin, pan_last4 (never full PAN unless D12), contact, address, kyc_status | user_id UQ |
| host_properties | N | host_profile_id, name, property_type, address, city, state, pincode, lat, lng, parking_total, parking_offered, ownership_basis (OWNED/LEASED/AUTHORIZED), electricity_connection_id, expected_capacity_kw, preferred_charger (AC/DC, kW), status (DRAFT/ACTIVE_LISTING/LIVE/ARCHIVED), discom_id (routed by pincode) | idx host_profile_id; idx pincode |
| host_applications | N | property_id, previous_application_id, status, submitted_at, decided_at, assigned_cpo_org_id, assigned_reviewer_id | **partial UQ(property_id) WHERE non-terminal** |
| approval_steps | N | application_id, track (ORELSE/DISCOM), status, decided_by, decided_at, comment, evidence_document_id, discom_request_id | **UQ(application_id, track)** |
| onboarding_milestones | N | application_id, type, status, owner_user_id, planned_date, done_at, notes | UQ(application_id, type) |
| host_requirement_templates | N | property_type, document_type, mandatory, milestone types | UQ(property_type, document_type) |
| host_agreements | N | property_id, finance_contract_ref, status, start/end, document_id | idx property |

### 8.7 DISCOM
As in §4.1. Key constraints: discoms.code UQ; discom_regions UQ(discom_id, code); discom_region_pincodes UQ(region_id, pincode) with idx pincode; electricity_connections UQ(discom_id, consumer_number) and CHECK(num_nonnulls(site_id, host_property_id) ≤ 1); utility_meters UQ(discom_id, meter_number); utility_meter_readings UQ(meter_id, reading_at, source); tariff profiles use an exclusion constraint on (discom_id, category_code, daterange) (needs `btree_gist`, D8; otherwise enforced in the service).

### 8.8 Shared
| Table | St | Columns | Notes |
|---|---|---|---|
| documents | N | owner_type, owner_id, document_type, storage_key, original_filename, mime, size, sha256, uploaded_by, verification_status, verified_by, verified_at, expiry_date, scan_status | idx (owner_type, owner_id); storage is private; downloads use 5-min signed URLs after an authorization check |
| information_requests | N | target_type/id (application, discom_request), requested_by, message, due_at, responded_at, response | Shared by both tracks |
| workflow_history | N | entity_type, entity_id, from_status, to_status, actor_user_id, actor_type, comment, at | Append-only; idx (entity_type, entity_id, at) |

### 8.9 Migration safety rules
1. Prerequisites: version control, then a `flyway info` + schema diff of the dev DB (because of `ddl-auto: update`), then switch to `validate`.
2. Changes are additive only: new nullable columns, new tables, new indexes `CONCURRENTLY` (in a non-transactional migration).
3. Data backfills go in separate migrations and are idempotent.
4. Enum/status changes are additive (VARCHAR columns, so no DB enum changes).
5. Before adding a UQ, check for duplicates with a pre-check query and fail with a clear message.
6. Nothing is dropped or renamed until two releases later.
7. Integration tests run every migration on Testcontainers Postgres, never H2. The current H2 `create-drop` test setup does **not** test migrations, which is a gap.

---

## 9. Security and permissions

### 9.1 Permission catalogue (additions to the existing permissions)
`DISCOM_VIEW, DISCOM_MANAGE, DISCOM_REQUEST_CREATE, DISCOM_REQUEST_DECIDE, ELEC_CONNECTION_VIEW/MANAGE, UTILITY_METER_VIEW/MANAGE, HOST_SELF, HOST_APPLICATION_REVIEW, HOST_MILESTONE_MANAGE, SITE_ACTIVATE, CMS_REGISTRATION_MANAGE, SESSION_COMMAND, SESSION_RECONCILE, LIVE_OPS_VIEW, DRIVER_PII_VIEW, FINANCE_STATUS_VIEW, DOCUMENT_VERIFY, DRIVER_SELF`.

### 9.2 Matrix
F = full · S = write within scope · R = read within scope · O = own only · A = aggregate only · — = none

| Capability | SUPER | ORG_ADM | CPO_ADM | SITE_MGR | EV_OP | FLEET_MGR | FIN_VIEW | AUDITOR | HOST | DISCOM_OFF | DRIVER |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Organizations | F | R own | R own | — | — | — | — | R | — | — | — |
| Users & roles | F | S org (no SUPER) | S org ops roles | — | — | — | — | R | — | — | — |
| Sites/stations/chargers CRUD | F | S org | S org | S assigned sites (no delete) | R sites | — | R | R | A own site | — | public |
| CMS registration | F | — | S | R | R | — | — | R | R own (status) | — | — |
| Session commands start/stop/unlock/reset | F | S | S | S sites | S sites | — | — | — | — | — | O start/stop own |
| Session reconcile | F | — | S | S sites | — | — | — | R | — | — | — |
| Live ops dashboard | F | R org | R org | R sites | R sites | R fleet sessions | R | R | A own sites (no PII) | — | — |
| Driver PII | F | R org | R org | masked | masked | R fleet drivers | — | R (logged) | — | — | O |
| Tariffs | F | S | S | R | R | R | R | R | R own site | — | public |
| Finance statuses/amounts | F | R | R | R sites | — | R fleet | R org | R | O revenue share (Finance) | — | O own |
| DISCOM master/regions/officers | F | — | R | — | — | — | — | R | — | R own DISCOM; S officers if DISCOM admin flag | — |
| Electricity connections / meters | F | S org | S org | R sites | R sites | — | — | R | O own property (R; create draft) | R/S region | — |
| DISCOM requests | F | create/R org | create/R | create/R sites | — | — | — | R | create/R own | **decide** region | — |
| DISCOM tariff profiles | F | R | R | R | — | — | R | R | — | S own DISCOM | — |
| Host profile/properties/applications | F | — | R/S assigned | — | — | — | — | R | O | R region (DISCOM track only) | — |
| ORELSE approval decision | F | — | S (if platform/CPO reviewer) | — | — | — | — | R | — | — | — |
| Milestones | F | — | S | S (inspection/install) | — | — | — | R | R own | — | — |
| Site activation | F | — | S | — | — | — | — | R | — | — | — |
| Documents | F | S org | S | R sites | — | — | — | R | O | R linked requests | O |
| Audit logs | F | R org | R org | — | — | — | — | R | — | — | — |
| Driver vehicles/favourites/history | F | — | — | — | — | — | — | — | — | — | O |

### 9.3 Enforcement
1. **Authentication:** JWT access token (15 min), plus a refresh token rotated and stored as a hash in `refresh_tokens`. Web uses an httpOnly SameSite cookie for refresh (moving off localStorage). Mobile uses secure storage. Self-registration is open only for the DRIVER and HOST user types and gives a fixed role. Staff are created by admins only.
2. **Capability:** `@PreAuthorize("hasAuthority('X')")` on every controller method (114 exist now, and every new one needs one). A test asserts that every mapped endpoint has a `@PreAuthorize` or is on the explicit public allow-list.
3. **Resource scope:** extend the existing `AccessControlService` into `ScopeResolver` strategies: OrgScope, SiteScope (existing user_site_access), FleetScope (existing), **HostOwnershipScope** (host_profile.user_id = principal), **DiscomRegionScope** (officer regions with descendants, via a recursive CTE), **DriverSelfScope** (resource.user_id = principal). Every service `get/list` calls `assertAccess`, or passes the scope set into the repository query. A cross-tenant request returns **404** (not 403) to avoid leaking existence.
4. **Field-level:** PII masking in mappers based on `DRIVER_PII_VIEW`.
5. **Webhooks:** HMAC signature, timestamp within 5 min, optional IP allow-list, inbound_events dedup. Secrets come from env.
6. **Documents:** private bucket, authorization check before minting a signed URL, content-type allow-list, size limit, virus-scan status before reviewers can see the file.
7. **Frontend:** `ProtectedRoute requiredPermission` (exists) plus a per-portal layout guard by user_type. This is **UX only**. The backend is authoritative.
8. **Audited operations:** login success/failure, role/permission/scope changes, user enable/disable, session commands, reconciliation decisions, connector ops-block, tariff changes, approval decisions, milestone waivers, site activation, document download (who and when), DISCOM credential config changes, outbox manual retries, PII views on export.

---

## 10. UI/UX architecture

### 10.1 Structure
One Vite SPA (justified: shared auth, API client, tokens and components, a small team, and no separate deployment yet). Route groups are lazy-loaded so B2C users never download B2B code:

```
/login, /register/driver, /register/host, /become-a-host (public landing)
/ (B2B portal: AppLayout with sidebar)       → staff user_types
/host/*  (HostLayout: top nav + progress)    → HOST
/discom/* (B2B layout, DISCOM nav set)       → DISCOM officers
/app/*   (DriverLayout: bottom tabs, PWA)     → DRIVER + public discovery
```
Shared folders: `ui/` (design-system primitives), `features/*` (per domain: api, hooks, components), `layouts/`. The existing `components/common` become the primitives once tokenized.

### 10.2 B2B portal (desktop/tablet ≥ 1024 primary)
- **Admin dashboard:** KPI row, network map, alerts feed, integration health (CMS / Finance / DISCOM).
- **Operator live dashboard:** §7. A sticky KPI strip, then the live table, then a right-hand session drawer (chart, history timeline, commands, finance panel).
- **Sites:** list (filters), detail tabs: Overview · Stations & chargers · Electricity connection · Tariffs · Sessions · Documents · Host (if linked).
- **Chargers:** inventory table, per-charger page with connectors, CMS registration card, heartbeat, command buttons (confirm dialogs with a reason).
- **Sessions:** history with filters, plus a reconciliation queue.
- **DISCOM:** DISCOM list, region tree, officers, connections, requests kanban/table, integration config and logs, tariff profiles with effective-date timeline.
- **Host applications (admin):** pipeline board by status. The application page shows two independent approval cards side by side, a milestones checklist, documents with verify actions, information requests, and an activation panel listing the guard results (✓/✗ per check).
- **Reports:** energy, utilization, sessions, finance status, DISCOM energy cost (reference), with export.

### 10.3 Host portal (responsive, tablet/mobile friendly)
Registration wizard (profile → first property → documents), property list, property detail, an **application tracker** (a stepper showing both approval tracks as parallel lanes plus milestones), documents (with a missing-document checklist and upload), information requests inbox, installation progress, active station stats (aggregated energy and sessions), earnings (Finance-sourced, shown only if an agreement exists), agreements.

### 10.4 B2C driver (mobile-first, 360–430 px design target, PWA)
Bottom tabs: **Map · List · Charging · History · Account**.
- Login/registration (email or OTP, D6), vehicle onboarding (model picker → connectors auto-filled).
- Map: clustered markers coloured by availability state, a search bar (geocode), a filter sheet (connector, kW, available-only, price), a location-permission explainer and fallback to city search.
- Station details: hero, address, distance, **Navigate**, favourite, connector cards with state and "as of" time, tariff box (rate per kWh, idle fee, "estimate" wording), amenities, hours.
- Charging: connector select → pre-check → "Waiting for charger" (plug-in guidance, timeout message) → **Live** (big kWh, kW, duration, estimated ₹ labelled, tariff, start time, Stop) → Stopping → **Summary** (final kWh, estimated ₹, "Invoice pending" → final amount + payment status when available).
- History: list → detail with a receipt section.
- Account: profile, vehicles, favourites, theme, consents, sign out.

### 10.5 Design system
**Tokens** (CSS variables, with Tailwind mapped to semantic names; the existing dark theme is kept exactly as the `dark` token set):

| Token | Light | Dark |
|---|---|---|
| --color-canvas | #F8FAFC | #0B1120 |
| --color-surface | #FFFFFF | #0F172A |
| --color-surface-muted | #F1F5F9 | #151E2E |
| --color-border | #E2E8F0 | #1E293B |
| --color-text | #172033 | #F1F5F9 |
| --color-text-muted | #64748B | #94A3B8 |
| --color-primary | #2563EB (D9) | #10B981 |
| --color-success / warning / error / info | #16A34A / #D97706 / #DC2626 / #0284C7 | #22C55E / #F59E0B / #EF4444 / #38BDF8 |
| Availability: available / occupied / faulted / offline / stale / unknown | success / primary / error / slate-500 / warning outline / slate-400 dashed | same semantics |

- **Typography:** Inter. 12/16 caption, 14/20 body, 16/24 body-lg, 18/28 h4, 20/28 h3, 24/32 h2, 30/36 h1. Weights 400/500/600. `tabular-nums` for all metrics.
- **Spacing:** 4-px grid. Card padding 16 (mobile) / 20 (desktop). Section gap 24.
- **Radius:** 6 inputs, 8 buttons, 12 cards, 16 sheets.
- **Shadow:** light: sm `0 1px 2px rgb(16 24 40/.05)`, md `0 4px 12px rgb(16 24 40/.08)`. Dark uses borders instead of shadows.
- **Components:** Button (primary/secondary/ghost/danger; sm/md/lg; loading), Input/Select/Textarea/FileUpload with label, help and error, Card, StatCard (with a "basis" label for estimate vs final), DataTable (sticky header, density toggle, server pagination, column visibility, empty/error/loading states), StatusBadge (one mapping per domain enum), Stepper/Timeline, Drawer, Modal, Toast, Tabs, MapView wrapper, AmountDisplay (`kind=estimated|submitted|invoiced|collected` drives the label and style).
- **Charts:** Recharts (existing) with a token palette that has checked contrast in both themes.
- **Breakpoints:** sm 640, md 768, lg 1024, xl 1280. B2B tables collapse to cards below md.
- **Theme selection:** Light / Dark / System. Stored in localStorage at once, then in a user preference. `data-theme` is set on `<html>` before first paint to avoid a flash. **Light is the default for Host and B2C, and the B2B default is the user's choice** (D9).
- **Accessibility:** WCAG 2.1 AA contrast, focus rings, 44-px touch targets in B2C, colour never the only signal for status (icon + text).

---

## 11. Final roadmap

**Critical path:** P0 → P1 → P3 → **P7 (needs D1/D3 for go-live)**. DISCOM (P5) → Host (P6), because Host needs the DISCOM track and documents (P4). Theme (P2) is independent and can run in parallel after P0.

```mermaid
flowchart LR
  P0[P0 Safety net] --> P1[P1 Session lifecycle & integration hardening]
  P0 --> P2[P2 Design tokens & light theme]
  P1 --> P3[P3 Operator live dashboard]
  P0 --> P4[P4 Roles, scopes, documents, workflow base]
  P4 --> P5[P5 DISCOM]
  P5 --> P6[P6 Become a Host]
  P1 --> P7[P7 B2C driver]
  P4 --> P7
  P2 --> P7
  P1 --> P8[P8 Live CMS/Finance adapters]
  P5 --> P8b[P8b DISCOM API adapters per DISCOM]
  P7 --> P9[P9 Mobile readiness, reports, scale]
```

| Phase | Objective | Backend | Frontend | DB | API | Integration deps | Tests | Acceptance | Risks |
|---|---|---|---|---|---|---|---|---|---|
| **P0 Safety net** (needs your go-ahead for each action) | Make changes safe and reversible | Secrets to env (dev defaults in `application-dev.yml` only), `ddl-auto: validate`, Flyway `validate-on-migrate: true`, out-of-order false, Testcontainers test profile | Replace silent `sampleData` fallbacks with error states | Schema diff of the dev DB against migrations; a corrective migration if drift is found | none | none | Existing 3 test classes on Postgres; migration test | App boots with validate; no secrets in tracked config; tests green | Drift already present in the dev DB |
| **P1 Lifecycle hardening** | Charging truth comes from CMS | SessionLifecycleService, state machine, session_commands, history, webhook verifier, inbound_events, scheduled outbox relay + backoff + DEAD, timeouts/reconciliation scheduler, CMS-local sessions, finance status split, refund deprecation, connector status ownership fix, fleet_vehicles fix | Session pages show the new states; reconciliation queue | V10–V13 (sessions columns, commands, history, inbound_events, idempotency_keys, finance_syncs columns, outbox columns, fleet_vehicles index) | Idempotency-Key header; reconciliation endpoints | Mock CMS gains a **simulator mode** (emits START/METER/STOP webhooks with delays, duplicates and reordering) | Unit tests on the state machine (every transition), integration tests for dup/out-of-order/missing events, ArchUnit single-writer test | Accepted-but-unconfirmed is never IN_PROGRESS; duplicate webhook is a no-op; local stop is billed exactly once; finance retry is idempotent | Unknown real CMS semantics, which may need rework in P8 |
| **P2 Theme** | Light option with dark unchanged | — | Tokens, Tailwind mapping, primitives refactor, page-by-page migration, selector | — | — | — | Visual snapshot per page in both themes (Playwright) | Both themes on all pages; dark matches the baseline screenshots | Large class migration (738 usages) |
| **P3 Operator live** | Live ops view | `/operations/live/*`, scope-filtered SSE, AvailabilityResolver, cms_link_health | Live dashboard + drawer, AmountDisplay | indexes, connectors.cms_status_at | 4 endpoints + SSE | — | Scope tests per role; SSE leakage test | Operators see only assigned sites; amounts labelled; stale states shown | SSE connection load |
| **P4 Foundations** | Roles, scopes, docs, workflow | New roles/permissions seed, ScopeResolver strategies, self-registration (DRIVER/HOST), refresh_tokens, documents + StoragePort (MinIO dev), workflow_history, information_requests, the "every endpoint guarded" test | Portal layouts, route groups, role admin updates | V14–V16 | /auth/register/*, /documents/** | Storage choice (D11) | Permission-matrix tests (parameterized) | Every matrix cell has a passing test | Role migration (OPERATOR→EV_OPERATOR) |
| **P5 DISCOM** | Multi-DISCOM records + workflow | discom module, utilityenergy, adapter SPI (Manual, Document), config codes, tariff profiles, CSV import | DISCOM admin, DISCOM officer portal | V17–V18 | /discoms/**, /electricity-connections/**, /discom-requests/**, /utility-meters/** | none (manual first) | Region-scope tests; request lifecycle; overlapping tariff prevention | Two DISCOMs from different states configured with different codes and no code change | Hierarchy differences between DISCOMs |
| **P6 Become a Host** | Full onboarding to activation | host module, HostApplicationService, HostActivationService, cms_registrations, requirement templates | Landing, registration wizard, host portal, admin pipeline | V19–V20 | /host/**, /admin/host-applications/**, /cms-registrations/** | DISCOM track (P5); CMS heartbeat (mock) | Guard tests (each failing check), dup conversion race test, resubmission tests | No activation unless every check passes; one site per property | Commercial model (D5) |
| **P7 B2C driver** | Discover and charge | driver, discovery, driver sessions façade, driver_auth_tokens, vehicle_models seed | `/app` PWA: map, list, details, charging, history, account | V21–V22 | /public/stations/**, /driver/** | Maps tiles (D7); payment readiness (D3); OTP (D6) | E2E on the simulator: happy path + timeout + dup tap + offline charger | Full journey on mock; stale/unknown never shown as available | **Go-live blocked on D1/D3** |
| **P8 Live adapters** | Real CMS/Finance | LiveCmsAdapter, LiveFinanceAdapter matching the provided specs; contract tests | — | — | — | **D1, D3** | WireMock contract + sandbox tests | Sandbox end-to-end session invoiced | Spec gaps |
| **P8b DISCOM API** | Per-DISCOM automation | <Discom>RestAdapter for each authorized DISCOM | Config UI already exists | — | — | Official docs + credentials | Contract tests | Adapter switch without code change elsewhere | Per-DISCOM effort |
| **P9 Scale & mobile** | Native app readiness | OpenAPI-published client SDK, device tokens + push, meter_readings partitioning, report jobs | — | partitions | /devices | Push provider | Load tests | Native app can use the API unchanged | — |

---

## 12. Final review checklist

| # | Question | Answer |
|---|---|---|
| 1 | Inspected rather than assumed? | **Yes.** Entities, migrations V1–V9, services, controllers, security config, CMS/Finance ports and mocks, and the frontend routes and theme were read. The previous docs were not relied on. |
| 2 | Reused existing functionality? | **Yes.** RBAC tables, AccessControlService, the site→station→charger→connector hierarchy, charging_sessions, meter_readings, finance_syncs, the outbox, integration_errors, audit, notifications/SSE, vehicles/fleets, the CmsClient and SouthboundFinanceClient ports, and the React SPA and components are all reused. |
| 3 | Avoided duplicate CMS / Finance / session functionality? | **Yes.** One sessions table and one status writer. Connector state comes only from CMS. Refunds and invoicing are moved to Finance. Amounts are split by owner. |
| 4 | Host dual approval complete? | **Yes.** Independent approval_steps, a separate DISCOM request, milestones, CMS registration as its own entity, an activation guard with a DB uniqueness backstop, and reject/withdraw/resubmit rules (§3). |
| 5 | DISCOM configurable? | **Yes.** Per-DISCOM config codes, region hierarchy, versioned tariff profiles, an adapter SPI with manual default, a credential reference and per-DISCOM workflow toggles (§4). |
| 6 | Discovery and navigation planned? | **Yes.** API, radius and paging limits, distance, filters, availability states including STALE/UNKNOWN, map, deep-link navigation (§5). |
| 7 | Charging flow uses CMS confirmation? | **Yes.** START_PENDING until the CMS START event. COMPLETED only on the CMS STOP event. Timeouts never assume success (§6). |
| 8 | Estimated vs final amounts separated? | **Yes.** Three fields with separate owners, an AmountDisplay component, and "Collected" only on Finance PAID (§7, §10). |
| 9 | Backend resource-level authorization? | **Yes.** Capability + ScopeResolver per resource type + 404 on cross-tenant + an every-endpoint-guarded test + audit (§9). |
| 10 | Safe migrations? | **Yes, conditional on P0.** Drift check first. Additive only. Pre-checks before UQs. Testcontainers migration tests. Nothing dropped for two releases (§8.9). |
| 11 | Future mobile app? | **Yes.** Stateless versioned REST, refresh token rotation for devices, SSE (or a WebSocket fallback later), deep-link navigation, an OpenAPI client, device tokens in P9. |
| 12 | All requirements in the roadmap? | **Yes.** See the §1 traceability table. Requirements 10/11/14 go live only after D1/D3. |

---

## 13. Unresolved decisions (each with the safest recommendation)

| ID | Decision | Safest recommendation |
|---|---|---|
| D1 | CMS API spec: transaction id timing, event ids, status/transaction query endpoint, auth | Build against the simulator. Do not go live until the spec is received and contract-tested. Keep the CmsClient port unchanged until then. |
| D2 | idTag for app users / RFID support | An opaque per-driver token in `driver_auth_tokens`, never the user UUID. Support RFID mapping in the same table. |
| D3 | B2C payment model (prepaid wallet / pre-auth / postpaid) and who owns it | Finance owns it. ORELSE calls a "payment readiness" check before start. Until D3 is decided, B2C runs in pilot mode limited to invited/postpaid users. |
| D4 | Refund ownership | Remove refunds from ORELSE (deprecate the endpoint; link to Finance). |
| D5 | Is ORELSE always the CPO for host sites? Revenue share? | Assume ORELSE (or one assigned CPO org) operates the site and the host never gets operator rights. Revenue share figures come only from Finance. |
| D6 | Driver auth: email+password vs phone OTP | Email + password at launch. Add phone OTP once an SMS provider with DLT registration is approved. |
| D7 | Maps provider | MapLibre GL + an OSM-based tile service (or Mappls if Indian address quality matters more), with deep-link navigation. No dependency on a paid directions API. |
| D8 | PostGIS / btree_gist extensions | Allowed is better. Without them: bounding box + haversine, and the tariff overlap check in the service layer. The design works either way. |
| D9 | Light theme primary colour and default theme per portal | Blue #2563EB for light and emerald kept for dark. Light is the default for Host and B2C. |
| D10 | Retention for meter readings, documents and audit | Meter raw 24 months then aggregate. Sessions, finance mirror and audit kept indefinitely. Documents kept for the agreement term plus 8 years (to be confirmed with legal). |
| D11 | Document storage (S3 / Azure / on-prem MinIO) and the secret manager | An S3-compatible API behind StoragePort (MinIO in dev), so the choice doesn't change the code. Secrets in the cloud secret manager. |
| D12 | KYC data for hosts (PAN/Aadhaar) | Do not store Aadhaar. Store PAN only if Finance needs it for payouts, encrypted, otherwise pass it straight to Finance. |
| D13 | First DISCOMs to configure and any official API access | Start with the manual adapter for the first two DISCOMs where sites are planned. |
| D14 | Driver PII visibility for operators | Masked by default. Unmasked only with DRIVER_PII_VIEW, and audited. |
| D15 | Version control and P0 actions in the repo | Required before any implementation. Each action waits for your explicit approval. |

*End of design. Awaiting your approval; nothing will be implemented until you say so.*
