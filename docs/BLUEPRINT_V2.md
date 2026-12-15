# ORELSE EV Mobility — Architecture & Implementation Blueprint v2

Status: **DRAFT for approval** · Date: 2026-12-14 · No application code, migrations or existing files were changed.

This is an independent review of the code in `D:\orelse\EV_MOBILITY`. The earlier `docs/ARCHITECTURE.md` and `docs/PHASE0_PHASE1_DESIGN.md` were not taken as correct. Every finding below comes from the source.

---

## 1. Existing project architecture assessment

| Layer | Finding |
|---|---|
| Backend | Java 21, Spring Boot 3.3.5, a modular monolith (`com.orelse.evmobility.modules.*` + `integration.*`), Spring Data JPA, Spring Security with stateless JWT (jjwt 0.12.6), springdoc, Lombok, Actuator. About 225 Java files. |
| Database | PostgreSQL with Flyway migrations V1–V9. UUID keys, `TIMESTAMPTZ`, optimistic `version` columns. |
| Frontend | React 18 + TypeScript 5.6 + Vite 6 + Tailwind 3.4, react-router 6, axios, recharts, lucide. One SPA, **dark theme only** (`bg-slate-950`, 738 hard-coded `slate-*` classes). |
| Tests | 3 backend test classes (RBAC security, notifications, context). No frontend tests. |
| Docs | Earlier architecture docs and a Postman collection. |
| Repo | **Not a git repository.** Do this before any change (see §17). |

### Critical findings (must fix before new features)
1. **Session lifecycle breaks the core rule.** `ChargingSessionServiceImpl.startSession` sets `IN_PROGRESS`, `startTime` and connector `CHARGING` as soon as `remoteStartTransaction` is *accepted*. `stopSession` sets `COMPLETED` straight after sending RemoteStop and creates the finance record. Both must wait for CMS confirmation events.
2. **Two writers for completion.** Both `stopSession` and the `CmsWebhookController` STOP event mark sessions `COMPLETED`. Only `stopSession` creates `finance_syncs` and outbox rows, so a session stopped at the charger (cable pulled, RFID) is **never billed**.
3. **Webhook signatures are accepted but never checked** (`X-Webhook-Signature`, `required=false`, unused). The webhook routes are `permitAll`. Anyone could forge session or payment events.
4. **No inbound event deduplication.** CMS and Finance webhooks have no event-id or idempotency table.
5. **Tariff is hard-coded.** The fallback rate is `new BigDecimal("20.00")`. The amount is computed in ORELSE and sent to Finance as a final "billed" amount. That conflicts with Finance owning invoicing.
6. **`hibernate.ddl-auto: update` runs alongside Flyway** (and `validate-on-migrate: false`, `out-of-order: true`). The schema can drift silently from the migrations. It should be `validate`.
7. **Secrets are committed** in `application.yml`: the JWT secret, plus mock CMS/Finance keys and webhook secrets.
8. **Outbox dispatch is manual only** (`POST /integration/outbox/dispatch`). There is no `@Scheduled` relay, and the payload is built with `String.format` instead of a typed DTO.
9. **Schema bug:** `fleet_vehicles` has `UNIQUE (vehicle_id, is_active)`. A vehicle can then have only one *inactive* history row, so a second reassignment fails. It should be a partial unique index `WHERE is_active`.
10. **Frontend falls back to `sampleData.ts`** in 9 pages. Real API failures can look like data.
11. JWTs are kept in `localStorage`, which is an XSS exposure. `POST /auth/register` exists but is not `permitAll`. It is an admin-creates-user path, not self-registration.

---

## 2. Existing feature inventory

| Area | Status | Notes / reuse |
|---|---|---|
| Login, JWT, refresh, `/me` | ✅ Implemented | Reuse. Add self-registration for drivers and hosts. |
| Organizations | ✅ Basic (list/create) | Reuse. Add `org_type` (CPO, HOST_BUSINESS, DISCOM, FLEET, PLATFORM). |
| RBAC (roles, permissions, user_roles, role_permissions, 114 `@PreAuthorize`) | ✅ Implemented | Reuse. Add HOST, DISCOM_OFFICER, CPO_ADMIN and new permissions. |
| Scope: org / site / fleet (`AccessControlService`, `user_site_access`, `user_fleet_access`) | ✅ Implemented | Extend with host-property, DISCOM-region and driver-self scopes. |
| Sites → Stations → Chargers → Connectors | ✅ CRUD (stations have no controller) | Reuse. Add a station API, amenities, public visibility and opening hours. |
| Tariffs (`tariff_references`) | 🟡 Partial | Only a flat ₹/kWh rate plus an idle fee. Used for *estimates* only. |
| Charging sessions | 🟡 Partial, **unsafe lifecycle** | Rework the state machine (§9). Keep the table. |
| Meter readings / live session | 🟡 Partial | Ingestion through the webhook works. Live data is polling only. |
| CMS integration | 🟡 Mock adapter + 3 webhooks | Keep the `CmsClient` port. The real CMS API is **unknown**. |
| Finance integration | 🟡 Mock adapter, `finance_syncs`, payment callback, refund | Keep the port and the table. Refunds should move to Finance's ownership. |
| Outbox / integration errors | 🟡 Tables + manual dispatch | Add a scheduled relay, backoff and dead-letter. |
| Fleets, fleet drivers, vehicles | ✅ Implemented | Reuse vehicles for B2C (add owner and model catalog). |
| Dashboard / KPIs / occupancy | ✅ Implemented | Extend into the operator live dashboard. |
| Energy management | 🟡 Session-derived only | No grid or utility meters. DISCOM energy is new. |
| Reports (energy, fleets, financial) | 🟡 Basic | Extend later. |
| Notifications + SSE stream + heartbeat scheduler | ✅ Implemented | Reuse SSE for live sessions. |
| Audit logs | ✅ Implemented | Reuse for every workflow transition. |
| DISCOM module | ❌ None | New. |
| Become a Host | ❌ None | New. |
| B2C driver app / station discovery / maps | ❌ None | New. |
| Document storage | ❌ None | New (private object storage). |
| Light theme / theme switching | ❌ None | New. Tokenize the existing dark theme. |

**Duplication risks:** `energymanagement` vs `meterreadings` vs the planned DISCOM energy module (keep *session* telemetry apart from *utility* meter data). `OPERATOR` vs `EV_OPERATOR` in `RoleType`. `FinanceService.processRefund` duplicates Finance's job.

---

## 3. Target architecture

```mermaid
flowchart LR
  subgraph Clients
    B2B[B2B Portal<br/>CPO / Ops / Finance / Auditor]
    HOSTP[Host Portal]
    DISP[DISCOM Portal]
    B2C[Driver PWA<br/>→ future native app]
  end
  B2B & HOSTP & DISP & B2C -->|HTTPS JWT| API[ORELSE Backend<br/>Spring Boot modular monolith]
  API --> PG[(PostgreSQL)]
  API --> OBJ[(Private object storage<br/>S3-compatible)]
  API -- port: CmsClient --> CMS[Existing CMS<br/>OCPP owner]
  CMS -- signed webhooks --> API
  API -- outbox relay --> FIN[Existing Finance<br/>invoices / payments]
  FIN -- signed webhooks --> API
  API -- port: DiscomAdapter --> DISCOM[DISCOM systems<br/>manual / doc / API]
  B2C --> MAPS[Maps provider<br/>tiles, geocode, directions]
```

**Principles:** keep the modular monolith (no microservices yet). Use hexagonal ports for CMS, Finance, DISCOM, Maps and Storage. ORELSE owns operational data. CMS owns charger state truth and OCPP. Finance owns money truth. No shared databases.

---

## 4. Module and package structure (additions in **bold**)

```
com.orelse.evmobility
├── common, config, exception, security        (existing; + ScopeResolver strategies)
├── modules
│   ├── auth (users, orgs, roles)              existing → + self-registration, org_type
│   ├── sites (sites, stations)                existing → + StationController, public flags
│   ├── chargers (chargers, connectors, tariffs) existing
│   ├── sessions                               existing → state machine rewrite
│   ├── meterreadings, energymanagement        existing
│   ├── finance (finance_syncs = status mirror) existing → read-only mirror + callbacks
│   ├── fleets, vehicles                       existing → + vehicle_models, owner_user_id
│   ├── dashboard, reports, notifications, audit existing
│   ├── **discom**   (discoms, regions, officers, connections, requests, workflow)
│   ├── **utilityenergy** (utility meters, readings, bills/tariff refs — not session telemetry)
│   ├── **host**     (host profiles, properties, applications, approvals, milestones)
│   ├── **documents** (metadata, storage port, virus-scan status, signed URLs)
│   ├── **driver**   (driver profile, favourites, driver session façade)
│   ├── **discovery** (public station search, geo queries, availability projection)
│   └── **workflow** (generic status-history + approval-step engine, shared by host & discom)
└── integration
    ├── cms     (port, mock adapter, **live adapter when docs arrive**, webhook verifier, inbound_events)
    ├── finance (port, mock adapter, live adapter later, webhook verifier)
    ├── **discom** (DiscomAdapter SPI: Manual, DocumentBased, Rest<Discom>; credentials vault)
    ├── **maps**   (geocoding port)
    ├── **storage** (S3/MinIO port)
    └── outbox  (+ **scheduled relay**, backoff, DLQ), error
```

---

## 5. Database ER diagram (target)

```mermaid
erDiagram
  ORGANIZATIONS ||--o{ USERS : employs
  ORGANIZATIONS ||--o{ SITES : operates
  USERS }o--o{ ROLES : user_roles
  ROLES }o--o{ PERMISSIONS : role_permissions
  USERS ||--o{ USER_SITE_ACCESS : scoped
  SITES ||--o{ STATIONS : has
  STATIONS ||--o{ CHARGERS : has
  CHARGERS ||--o{ CONNECTORS : has
  CONNECTORS }o--|| TARIFF_REFERENCES : priced_by
  CHARGING_SESSIONS }o--|| CONNECTORS : on
  CHARGING_SESSIONS }o--|| USERS : driver
  CHARGING_SESSIONS }o--o| VEHICLES : vehicle
  CHARGING_SESSIONS ||--o{ METER_READINGS : telemetry
  CHARGING_SESSIONS ||--o{ SESSION_STATUS_HISTORY : history
  CHARGING_SESSIONS ||--o| FINANCE_SYNCS : billed_via
  VEHICLES }o--o| VEHICLE_MODELS : model
  USERS ||--o{ VEHICLES : owns
  USERS ||--o{ DRIVER_FAVOURITES : favourites

  DISCOMS ||--o{ DISCOM_REGIONS : serves
  DISCOMS ||--o{ DISCOM_OFFICERS : staff
  DISCOM_OFFICERS }o--|| USERS : login
  DISCOMS ||--o{ ELECTRICITY_CONNECTIONS : supplies
  ELECTRICITY_CONNECTIONS }o--o| SITES : powers
  ELECTRICITY_CONNECTIONS }o--o| HOST_PROPERTIES : powers
  ELECTRICITY_CONNECTIONS ||--o{ UTILITY_METERS : metered_by
  UTILITY_METERS ||--o{ UTILITY_METER_READINGS : reads
  DISCOMS ||--o{ DISCOM_REQUESTS : receives
  DISCOM_REQUESTS }o--o| ELECTRICITY_CONNECTIONS : about
  DISCOMS ||--o| DISCOM_INTEGRATION_CONFIGS : adapter

  HOST_PROFILES }o--|| USERS : owner
  HOST_PROFILES }o--o| ORGANIZATIONS : business
  HOST_PROFILES ||--o{ HOST_PROPERTIES : registers
  HOST_PROPERTIES ||--o{ HOST_APPLICATIONS : applies
  HOST_APPLICATIONS ||--o{ APPROVAL_STEPS : approvals
  HOST_APPLICATIONS ||--o{ ONBOARDING_MILESTONES : milestones
  HOST_APPLICATIONS }o--o| DISCOM_REQUESTS : discom_case
  HOST_PROPERTIES }o--o| SITES : becomes
  HOST_PROPERTIES ||--o{ HOST_AGREEMENTS : contracts

  DOCUMENTS }o--|| USERS : uploaded_by
  WORKFLOW_HISTORY }o--|| USERS : actor
  INBOUND_EVENTS }o--|| INTEGRATION_OUTBOX : unrelated
```

`DOCUMENTS` and `WORKFLOW_HISTORY` are polymorphic (`owner_type`, `owner_id`), so host, DISCOM and connection records share one implementation.

---

## 6. Existing versus new table inventory

### Reuse unchanged
`roles, permissions, role_permissions, user_roles, user_site_access, user_fleet_access, stations*, tariff_references, fleets, fleet_drivers, meter_readings, integration_errors, audit_logs, notifications*, notification_user_states, notification_preferences`

### Modify (additive, backward-compatible)
| Table | Change |
|---|---|
| `organizations` | + `org_type` (default `CPO`) |
| `users` | + `user_type` (STAFF/DRIVER/HOST/DISCOM), `phone_verified`, `email_verified`. `role_id` is already nullable. |
| `sites` | + `host_property_id` (nullable FK), `is_public`, `opening_hours` JSONB, `amenities` JSONB, `commissioned_at`. Index on `(latitude, longitude)`, or PostGIS (see Q8). |
| `connectors` | + `cms_last_status_at` (stale-status detection) |
| `vehicles` | + `owner_user_id` (nullable), `vehicle_model_id` (nullable). Make `vin` / `license_plate` uniqueness tolerate driver vehicles (VIN optional). |
| `charging_sessions` | + `start_requested_at`, `start_confirmed_at`, `stop_requested_at`, `stop_confirmed_at`, `cms_command_id`, `estimated_amount`, `tariff_snapshot` JSONB, `initiated_by` (DRIVER/OPERATOR/CMS_LOCAL). Partial unique index: one non-terminal session per connector. |
| `finance_syncs` | + `invoice_status`, `payment_status`, `final_amount` (from Finance), `finance_last_event_at`. Keep `total_amount_billed` and rename its meaning to *submitted usage amount*. |
| `integration_outbox` | + `idempotency_key UNIQUE`, `last_error`, `DEAD` status |
| `fleet_vehicles` | Replace `UNIQUE(vehicle_id,is_active)` with a partial unique index `WHERE is_active` (bug fix) |

### New tables
`session_status_history, inbound_events (source, external_event_id UNIQUE), vehicle_models, driver_favourites, discoms, discom_regions, discom_officers, discom_integration_configs (secret ref only), electricity_connections, utility_meters, utility_meter_readings, discom_requests, workflow_history, approval_steps, documents, host_profiles, host_properties, host_applications, onboarding_milestones, host_agreements`

**Key constraints:** `discoms.code` UNIQUE; `electricity_connections (discom_id, consumer_number)` UNIQUE; `utility_meters.meter_number` UNIQUE per DISCOM; `approval_steps (application_id, step_type)` UNIQUE; `inbound_events (source, external_event_id)` UNIQUE.

**Retention:** sessions, finance_syncs, audit and workflow history are never hard-deleted (soft status only). Raw `meter_readings` are partitioned by month, with a retention policy to decide (Q10). `documents` are kept for the agreement period plus a statutory period.

**Migration order:** V10 config hardening (no DDL) → V11 session lifecycle columns + history + inbound_events → V12 fleet_vehicles fix → V13 org/user types + vehicles → V14 documents + workflow → V15 DISCOM → V16 utility energy → V17 host → V18 discovery columns/indexes → V19 seed permissions/roles. Every migration is additive. Nothing is dropped until a later release.

---

## 7. API endpoint plan (new / changed)

Existing `/api/v1/*` routes are kept. New route groups:

| Group | Endpoints |
|---|---|
| Driver auth | `POST /auth/driver/register`, `POST /auth/otp/request` and `/verify` (if OTP is chosen, Q6) |
| Driver | `GET/PUT /driver/me`, `GET/POST/PUT/DELETE /driver/vehicles`, `GET /vehicle-models`, `GET/POST/DELETE /driver/favourites` |
| Discovery (public read) | `GET /public/stations?lat&lng&radiusKm&connectorType&minPowerKw&availableOnly`, `GET /public/stations/{id}` |
| Driver charging | `POST /driver/sessions` (start request, needs an `Idempotency-Key` header), `GET /driver/sessions/{id}`, `POST /driver/sessions/{id}/stop`, `GET /driver/sessions` (history), SSE `GET /driver/sessions/{id}/stream` |
| Operator live | `GET /operations/live/summary`, `GET /operations/live/sessions`, `GET /operations/sessions/{id}`, SSE `GET /operations/live/stream` |
| Stations | `GET/POST/PUT /stations` (missing today) |
| DISCOM | `/discoms` CRUD, `/discoms/{id}/regions`, `/discoms/{id}/officers`, `/electricity-connections` CRUD, `/discom-requests` (create, submit, `/{id}/transition`, `/{id}/history`), `/discom-integrations/{discomId}` (config, test, logs) |
| Utility energy | `/utility-meters`, `/utility-meters/{id}/readings` (manual + CSV import), `/utility-energy/reports` |
| Host | `POST /auth/host/register`, `/host/profile`, `/host/properties` CRUD, `/host/applications` (submit), `/host/dashboard` |
| Host admin | `/admin/host-applications` (list, review), `/{id}/approvals/{stepType}/decision`, `/{id}/milestones/{type}`, `POST /{id}/activate` (guarded) |
| Documents | `POST /documents` (multipart), `GET /documents/{id}/download-url` (short-lived signed URL), `PATCH /documents/{id}/verification` |
| Webhooks | Existing CMS and Finance paths, with HMAC check + `inbound_events` dedup. `POST /integration/discom/{code}/webhook` |

All list endpoints are paginated and scope-filtered on the server.

---

## 8. Role–permission matrix

Legend: **F** full · **S** scoped write · **R** scoped read · **O** own records only · — none

| Capability | SUPER_ADMIN | ORG_ADMIN | CPO_ADMIN | SITE_MGR | EV_OPERATOR | FLEET_MGR | FIN_VIEWER | AUDITOR | HOST | DISCOM_OFFICER | DRIVER |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Organizations / users | F | S (org) | S (org ops users) | — | — | — | — | R | — | — | — |
| Sites / stations / chargers | F | S | S | S (sites) | R (sites) | — | R | R | R (own linked site) | R (connections) | public read |
| Remote start/stop/unlock/reset | F | S | S | S | S (sites) | — | — | — | — | — | O (own session) |
| Live sessions dashboard | F | R | R | R (sites) | R (sites) | R (fleet) | R | R | R aggregate (own sites) | — | O |
| Driver PII on sessions | F | R | R | masked | masked | R (fleet drivers) | — | R | — | — | O |
| Tariffs | F | S | S | R | R | R | R | R | — | — | public read |
| Finance status / amounts | F | R | R | R (sites) | — | R (fleet) | R | R | R (own revenue share) | — | O |
| DISCOM master / officers | F | — | R | — | — | — | — | R | — | R (own DISCOM) | — |
| Electricity connections | F | S | S | R | R | — | — | R | R (own property) | R/S (region) | — |
| DISCOM requests (decide) | F | create | create | create | — | — | — | R | create (own) | decide (region) | — |
| Host applications (ORELSE decision) | F | S (if platform org) | S | — | — | — | — | R | O | R (DISCOM step only) | — |
| Site activation | F | S | S | — | — | — | — | R | — | — | — |
| Documents | F | S | S | R | — | — | — | R | O | R (linked requests) | O (none yet) |
| Audit logs | F | R (org) | R (org) | — | — | — | — | R | — | — | — |
| Driver profile / vehicles / favourites | F | — | — | — | — | — | — | — | — | — | O |

**Enforcement:** `@PreAuthorize(hasAuthority(...))` for capability, plus `AccessControlService` scope checks in the service layer, plus repository queries filtered by the resolved scope set. New resolvers: `HostOwnershipScope` (host_profile → properties), `DiscomRegionScope` (officer → discom + regions → connections/requests) and `DriverSelfScope` (principal.userId). HOST never inherits operator permissions. A host whose company is also a CPO gets two separate role grants.

`OPERATOR` (legacy) maps to `EV_OPERATOR` through a data migration. The enum value is kept for one release.

---

## 9. CMS integration design

**What we know:** only the ORELSE side of the contract exists (`CmsClient` with remoteStart/Stop/unlock/reset, plus 3 inbound webhooks). **The real CMS API is not documented in the repo. I will not invent it.**

**Plan:**
1. Keep `CmsClient` as the port. When documents arrive, build `LiveCmsAdapter` (`app.integration.cms.mode=live`) to match them.
2. **Session state machine** (enforced in one `SessionLifecycleService`):

```
REQUESTED ─(CMS accepted cmd)→ START_PENDING ─(CMS START event)→ IN_PROGRESS
     │                              │ timeout 90s/no event → FAILED (connector unchanged)
     └─(CMS rejected)→ FAILED       └─(CMS START event w/o request) → IN_PROGRESS (initiated_by=CMS_LOCAL)
IN_PROGRESS ─(stop request accepted)→ STOP_PENDING ─(CMS STOP event)→ COMPLETED → finance outbox
IN_PROGRESS ─(CMS STOP event: local stop / fault)→ COMPLETED → finance outbox
STOP_PENDING ─(timeout)→ stays STOP_PENDING + alert; reconciliation job asks CMS
```
   - The driver sees an "active session" only once it is `IN_PROGRESS`.
   - The connector status comes **only** from CMS status notifications, never from ORELSE commands.
   - `COMPLETED` is set in exactly one place, the CMS STOP handler. That handler writes finance_sync + outbox in the same transaction.
   - Every transition goes to `session_status_history`.
3. **Inbound hardening:** HMAC-SHA256 signature check with timestamp tolerance (exact scheme per CMS docs). Insert into `inbound_events` before processing (duplicates return 200 with no effect). Apply events out of order by meter/timestamp monotonicity.
4. **Unknown sessions** (CMS reports a transaction ORELSE never requested, e.g. RFID at the charger): create a session with `initiated_by=CMS_LOCAL`, matching the user by idTag where possible.
5. **Reconciliation job:** a scheduled sweep of `START_PENDING`/`STOP_PENDING`/stale `IN_PROGRESS` sessions. It uses a CMS query endpoint if one exists (Q2), otherwise it alerts.

**Questions for the CMS team:** API spec, auth, event ids, whether a transaction id is returned synchronously or only in the START event, idTag format for app users, whether there is a query endpoint, and the meter value interval.

---

## 10. Finance integration design

**What we know:** only the `SouthboundFinanceClient` port (`createInvoice`, `processRefund`) and a mock exist. The Finance API is **unknown**.

**Boundary:** ORELSE sends **validated usage** (session id, energy kWh, start/stop, connector, tariff snapshot, customer reference, ORELSE estimated amount for cross-check). Finance returns invoice ref, final amount, invoice status and payment status. ORELSE **mirrors** those statuses in `finance_syncs` and never computes "collected revenue".

- The outbox row and finance_sync are created in the CMS STOP transaction. A `@Scheduled` relay (every 15s, exponential backoff, `DEAD` after N tries, then an integration_error and an alert) sends them with idempotency key `SESSION-{sessionId}`.
- The Finance webhook (`/integration/finance/payment-callback`) gets HMAC verification and inbound_events dedup. It updates the invoice/payment status.
- Nightly reconciliation: list sessions COMPLETED > 24h without INVOICED, plus a Finance status pull if Finance offers one.
- **Refunds:** stop processing them in ORELSE. Either deep-link to Finance or forward a refund *request* only (Q4).
- **Pre-authorisation / wallet for B2C drivers** is Finance's decision (Q3). It blocks B2C go-live.

UI amounts always carry a label: *Estimated (live)* · *Submitted usage* · *Final invoiced* · *Payment: Pending / Paid / Failed* · *Sync: Pending / Synced / Error*.

---

## 11. DISCOM integration design

- **Master data:** `discoms` (name, code, state, status, contacts), `discom_regions` (circle/division/sub-division hierarchy, PIN-code lists), `discom_officers` (user link, region assignments, designation).
- **Electricity connections:** consumer number, connection type (LT/HT), consumer category (free text plus a configurable per-DISCOM lookup, **no hard-coded state rules**), sanctioned load / contract demand with units, voltage, meter number and type, status, dates, documents, linked site or host property.
- **Requests and workflow:** `discom_requests` of type NEW_CONNECTION / LOAD_ENHANCEMENT / CATEGORY_CHANGE / OTHER. States: `DRAFT → SUBMITTED → UNDER_REVIEW ⇄ INFO_REQUESTED → APPROVED | REJECTED → CLOSED`. Transitions are validated by the shared `workflow` engine, each with actor, comment, documents and timestamp in `workflow_history`.
- **Adapters:** `DiscomAdapter` SPI with `ManualAdapter` (default: officers act in the DISCOM portal, or ORELSE staff record outcomes), `DocumentAdapter` (generates submission packs, tracks offline reference numbers) and per-DISCOM `RestAdapter` implementations **only once authorized docs and credentials exist**. `discom_integration_configs` stores the adapter type, endpoints and a *reference* to secrets (env vault, never plaintext), plus polling/webhook settings. Calls and errors are logged to `integration_errors` with `target_system=DISCOM:<code>`.
- **Energy:** `utility_meters` and `utility_meter_readings` (manual entry, CSV import, later adapter). Each reading has a source and a verified flag. Tariff information is stored as *reference data with effective dates* entered by users, not computed by rule.

---

## 12. Host application and dual-approval workflow

Entities: `host_profiles` (individual/business, GSTIN optional, contacts) → `host_properties` (type, address, lat/lng, parking, ownership basis, electricity details, desired capacity, charger preference, photos) → `host_applications` (one active per property).

**Two independent tracks plus operational milestones:**

```
Application: DRAFT → SUBMITTED → IN_REVIEW → (APPROVED_FOR_INSTALL | REJECTED | WITHDRAWN) → ACTIVATED
 approval_steps:
   ORELSE_APPROVAL : PENDING → INFO_REQUESTED → APPROVED / REJECTED      (ORELSE staff)
   DISCOM_APPROVAL : NOT_STARTED → linked discom_request status mirror   (DISCOM officer / adapter)
 onboarding_milestones (each PENDING/IN_PROGRESS/DONE/BLOCKED, owner, date, notes, documents):
   DOCUMENT_VERIFICATION, SITE_INSPECTION, AGREEMENT_SIGNED, INSTALLATION,
   CHARGER_INSTALLED, CMS_REGISTRATION (cms_charger_id confirmed by heartbeat), SITE_ACTIVATION
```

**Activation guard** (server-side, in one service method): both approvals are APPROVED, every mandatory milestone is DONE, at least one charger exists with a CMS heartbeat seen, and an active tariff is assigned. Only then can a CPO_ADMIN activate. Activation creates or links a `sites` row (`host_property_id`) under the **CPO's organization**. The host gets read-only access to that site's aggregates and to their revenue-share figures from Finance, if an agreement exists.

Host dashboard: properties, application timeline, missing documents (from a configurable checklist per property type), inspection details, installation progress, active stations, energy, earnings (Finance-sourced only) and agreements.

---

## 13. B2C driver journey

1. Register or log in (email+password now. Phone OTP needs an SMS provider, Q6). Then profile and vehicle setup from the `vehicle_models` catalog, which gives compatible connectors.
2. Discover: the map and list come from `GET /public/stations`, filtered by connector type, power and availability, sorted by distance. **The ORELSE DB is the source of truth.** The map provider gives only tiles, geocoding and directions. Directions open the native Google/Apple Maps deep link, so there is no paid directions API at first.
3. Station detail: connectors (type, kW, live status from CMS-fed DB, `cms_last_status_at` staleness flag), tariff, amenities, hours.
4. Select a compatible connector, then a pre-check (status AVAILABLE/PREPARING, not stale, payment readiness per Q3).
5. "Start charging" sends `POST /driver/sessions` with an Idempotency-Key. The UI shows **"Waiting for charger…"** (START_PENDING) with guidance to plug in.
6. On the CMS START event, the server pushes over SSE and the screen becomes the **Live session**: station, charger/connector, session id, status, kWh, kW, duration, tariff, start time, **Estimated amount** (clearly labelled).
7. Stop, then "Stopping…" (STOP_PENDING), then the CMS STOP event, then a **Completed** summary.
8. Receipt: final invoiced amount and payment status appear when Finance reports them. Until then the screen shows "Invoice pending".

Delivery: mobile-first **PWA** inside the same Vite app (lazy-loaded `/app/*` route group, its own layout). The API is designed stateless and versioned, so a future React Native / Flutter app reuses it unchanged.

---

## 14. Operator active charging dashboard

- **KPI strip:** active sessions · total chargers · available / occupied / offline / faulted · active power now (kW) · energy delivered by active sessions (kWh) · **estimated** active amount (₹, labelled).
- **Live table** (SSE refresh, 5s fallback polling): session id, station, charger, connector, driver/vehicle (masked per role), start, duration, kWh, kW, estimated ₹, status chip (START_PENDING, IN_PROGRESS, STOP_PENDING, stale-telemetry warning).
- **Filters:** organization (super admin), site, station, status. Pagination is on the server and scope-filtered.
- **Session drawer:** power/energy chart from meter_readings, status history timeline, CMS refs, command actions (stop/unlock/reset, permission-gated and audited), finance panel (estimated vs submitted vs invoiced vs paid, sync status, last error).
- **Completed today** tab with final amounts from Finance.

---

## 15. White theme design system

**Approach:** move the dark palette to CSS variables, so the existing dark theme is **kept exactly**. Add `[data-theme="light"]` with the requested colors. Tailwind's `colors` map to `rgb(var(--…))` semantic tokens (`bg-surface`, `bg-canvas`, `text-primary`, `border-subtle`…). Migrate the 738 `slate-*` usages page by page, starting with the shared components (`Card`, `StatCard`, `StatusBadge`, `Modal`, `Sidebar`, `TopNavbar`). A theme selector (Light / Dark / System) in TopNavbar and Settings is stored in `localStorage` and later in the user's preferences.

| Token | Light | Dark (existing) |
|---|---|---|
| canvas | #F8FAFC | #0B1120 |
| surface (cards) | #FFFFFF | #0F172A |
| text-primary | #172033 | #F1F5F9 |
| text-secondary | #64748B | #94A3B8 |
| border | #E2E8F0 | #1E293B |
| primary | #2563EB | brand #10B981 (keep, Q9) |
| success / warning / error | #16A34A / #D97706 / #DC2626 | same hues, tuned |

Elevation: `0 1px 2px rgb(16 24 40 / .05)` for cards, `0 8px 24px rgb(16 24 40 / .08)` for overlays. Radius 8/12. Inter at a 12/14/16/20/24/30 scale, tabular numbers for metrics. 4px spacing grid. Recharts series colors come from tokens and are checked for contrast in both themes. B2B is desktop-first (sidebar plus dense tables). B2C is a mobile-first bottom-tab layout with large touch targets.

---

## 16. Phased implementation roadmap

| Phase | Scope | Backend | Frontend | DB | Done when |
|---|---|---|---|---|---|
| **0. Safety net** | git init, CI build, secrets out of yml, `ddl-auto: validate`, baseline tests | Env-based config, test profile | Remove silent sampleData fallbacks (show error states) | none | Repo versioned. App boots with validate. Existing tests green. |
| **1. Session lifecycle & integrations hardening** | §9 state machine, webhook HMAC, inbound_events, outbox relay, finance status mirror, fleet_vehicles fix | SessionLifecycleService, verifiers, scheduler, reconciliation | Session pages show the new states | V11–V12 | Integration tests: accepted-not-started never shows active. Duplicate webhook = no-op. Local stop gets billed. |
| **2. Light theme** | Tokens, selector, shared components, all pages | — | §15 | — | Both themes pass a visual check on every page. Dark theme unchanged. |
| **3. Operator live dashboard** | §14 | `/operations/live/*`, SSE | Dashboard + drawer | Indexes | Scope tests per role. Amounts labelled. |
| **4. Roles, orgs, documents, workflow foundation** | New roles/permissions, scope resolvers, document storage, workflow engine | Storage port (MinIO for dev), signed URLs, scan hook | Role admin updates | V13–V14, V19 | Permission-matrix tests (one per cell group). |
| **5. DISCOM module** | §11 manual/doc adapters, utility meters, CSV import | discom, utilityenergy | DISCOM portal views + admin | V15–V16 | Officer limited to region. Full request lifecycle with history. |
| **6. Become a Host** | §12 | host module, activation guard | Public host landing + registration + host portal + admin review | V17 | Activation impossible without both approvals and milestones (tests). |
| **7. B2C driver** | §13 discovery, vehicles, favourites, charging journey | driver, discovery | `/app` PWA | V18 | E2E with mock CMS events: start→live→stop→invoice-pending. **Live go-live needs CMS + Finance docs (Q1–Q3).** |
| **8. Live adapters** | Real CMS, Finance, any DISCOM APIs | Adapters to match the provided specs | — | — | Contract tests against sandbox environments. |
| **9. Reports & mobile readiness** | Energy/host/DISCOM reports, API hardening for a native app | — | — | Partitioning | — |

Testing throughout: JUnit + Testcontainers Postgres for repositories/migrations, Spring Security tests for every new endpoint × role, WireMock for adapters, Vitest + React Testing Library for components, and Playwright smoke tests for the key journeys.

---

## 17. Technical risks and unresolved questions

**Risks:** no version control today (highest). `ddl-auto: update` may have already changed the dev DB beyond the migrations, so check with `flyway info` and a schema diff before V10. Unknown CMS/Finance contracts block live B2C. The SSE/notification load is unbounded per user. Location/PII handling for drivers needs DPDP Act 2023 compliance (consent, retention). Geo search without PostGIS works up to roughly 10k stations with a bounding-box plus haversine query.

**Questions needing your answer:**
1. **CMS:** product/vendor, API documentation, auth, event ids, sync vs async transaction id, query endpoint. Is it OCPP 1.6 or 2.0.1 behind it?
2. **CMS:** how should app users be identified to chargers (idTag format)? Are local RFID starts in scope?
3. **Finance:** API docs. Who handles B2C payment (prepaid wallet, card pre-auth, UPI autopay, postpaid)? Is pre-auth required before start?
4. **Finance:** should refunds and host revenue share live entirely in Finance? (Recommended: yes.)
5. **Host model:** is ORELSE always the CPO for host sites, or can a third-party CPO operate them?
6. **Driver login:** email/password only for now, or phone OTP (which needs an SMS provider and DLT registration)?
7. **Maps provider:** Google Maps Platform, Mapbox, MapmyIndia (Mappls) or OpenStreetMap/MapLibre? (Recommended: MapLibre + OSM tiles to start, native deep links for navigation.)
8. **PostGIS:** may we enable the extension on the database?
9. **Brand:** should the light theme primary be #2563EB (blue) while dark stays emerald, or should both use one brand color?
10. **Retention:** how long must raw meter readings and documents be kept?
11. **Document storage:** AWS S3, Azure Blob or on-prem MinIO?
12. Which DISCOMs come first, and has any of them provided official API access?

---

*Awaiting approval. No implementation will start until you approve this blueprint (fully or per phase).*
