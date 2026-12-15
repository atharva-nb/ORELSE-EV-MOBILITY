# ORELSE EV Mobility — System Architecture & Design Specification

---

## 1. Executive Summary & Requirements Breakdown

The **ORELSE EV Mobility** platform is an enterprise-grade electric vehicle (EV) charging and fleet management ecosystem. The platform acts as the central operational brain (**Northbound**), bridging physical charging hardware managed by an **Existing CMS (Charging Management System)** with an **Existing Finance Platform (Southbound)**.

```mermaid
flowchart LR
    subgraph Users ["Users & Operators"]
        Admin["Platform Admin"]
        FM["Fleet Manager"]
        Op["Station Operator"]
        Drv["EV Driver"]
    end

    subgraph Northbound ["Northbound: ORELSE EV Mobility Core"]
        ReactApp["React 18 + TS Frontend\n(SPA Dashboard)"]
        SpringBoot["Spring Boot 3 Backend\n(REST API + Business Engine)"]
        Postgres[(PostgreSQL 15+\nRelational & Telemetry)]
        ReactApp <-->|REST + SSE/WebSocket| SpringBoot
        SpringBoot <--> Postgres
    end

    subgraph ExistingCMS ["Existing CMS (Charger Management)"]
        CMSCore["CMS Central Controller\n(OCPP 1.6J / 2.0.1)"]
        Chargers["Physical EV Chargers\n(AC / DC Fast Chargers)"]
        CMSCore <-->|WebSocket| Chargers
    end

    subgraph Southbound ["Southbound: Finance Platform"]
        FinanceCore["Invoicing, Payments,\nRefunds & Reconciliation"]
        Ledger["ERP / Bank Settlement"]
        FinanceCore <--> Ledger
    end

    Users <--> ReactApp
    SpringBoot <-->|Bi-directional REST / Webhooks| CMSCore
    SpringBoot <-->|REST + Idempotent Callbacks| FinanceCore
```

### 1.1 Scope & Boundary Definitions

| Boundary | System | Core Responsibilities | Out-of-Scope / Delegated |
| :--- | :--- | :--- | :--- |
| **Northbound Core** | **ORELSE EV Mobility** (New) | Sites, stations, chargers, connectors registry; charging session orchestration; real-time telemetry and energy aggregation; fleet, vehicle, and driver management; operational dashboards & KPI analytics. | Does NOT establish direct OCPP WebSockets to physical chargers; does NOT calculate general-ledger taxes, process banking disbursements, or host payment gateways directly. |
| **Charger Management** | **Existing CMS** | Physical charger connectivity (OCPP 1.6J/2.0.1); firmware management, hardware diagnostics; low-level connector locking/unlocking; raw heartbeat and meter packet transmission. | Fleet quotas, end-user mobile app session logic, business tariffs, fleet allocations, financial billing. |
| **Financial Services** | **Southbound Finance** | Invoicing generation, payment gateway orchestration (cards, UPI, net banking, corporate terms), refund processing, revenue settlements between CPOs and site owners, bank reconciliation. | Real-time session monitoring, charging hardware telemetry, driver authorization rules. |

---

## 2. Complete System Architecture

### 2.1 Layered Architecture Model

The Northbound platform is structured as a **clean, modular monolith** in Java Spring Boot 3, designed for high throughput, maintainability, and clean domain isolation.

```mermaid
flowchart TD
    subgraph PresentationLayer ["1. Presentation Layer (React + TypeScript)"]
        UI_Sites["Sites & Station Map"]
        UI_Sessions["Live Session Monitor"]
        UI_Fleets["Fleet & Vehicle Manager"]
        UI_Analytics["KPI & Analytics Dashboard"]
        UI_Finance["Invoice & Billing Viewer"]
    end

    subgraph GatewaySecurity ["2. Gateway & Security Layer (Spring Boot)"]
        CORS["CORS & Rate Limiting"]
        JWTFilter["JWT Authentication Filter"]
        RBAC["Role-Based Access Control (Admin, Fleet Mgr, Operator, Driver)"]
    end

    subgraph ApplicationDomain ["3. Application & Domain Service Layer"]
        SiteSvc["Site & Charger Service"]
        SessionEngine["Session State Machine & Orchestrator"]
        TelemetrySvc["Telemetry Ingestion & Aggregation Service"]
        FleetSvc["Fleet & Vehicle Allocation Service"]
        AnalyticsSvc["Analytics & Reporting Service"]
    end

    subgraph IntegrationAdapters ["4. Integration Adapter Layer"]
        CMSAdapter["CMS Client Adapter\n(Outbound Commands & Inbound Webhooks)"]
        FinanceAdapter["Finance Client Adapter\n(Outbound Billing & Inbound Payment Webhooks)"]
    end

    subgraph PersistenceLayer ["5. Persistence & Data Layer"]
        JPA["Spring Data JPA (Hibernate)"]
        PostgresDB[(PostgreSQL 15+\nPartitioned Telemetry + Relations)]
    end

    PresentationLayer --> GatewaySecurity
    GatewaySecurity --> ApplicationDomain
    ApplicationDomain --> IntegrationAdapters
    ApplicationDomain --> JPA
    JPA --> PostgresDB
    IntegrationAdapters <--> CMSAdapter
    IntegrationAdapters <--> FinanceAdapter
```

### 2.2 Key Architectural Principles
1. **Asynchronous Telemetry Ingestion:** Meter readings arrive at high frequency (every 10-60s per active connector). The telemetry ingestion uses Spring `@Async` or an event queue with batch writes into PostgreSQL to prevent database connection exhaustion.
2. **Deterministic Session State Machine:** Charging session states follow strict transitions (`REQUESTED` -> `STARTING` -> `CHARGING` -> `STOPPING` -> `COMPLETED` -> `BILLED`). Invalid transitions trigger compensating actions.
3. **Idempotent Financial Dispatch:** Every session completion emits a unique, cryptographically random `Idempotency-Key` to Southbound Finance, preventing duplicate invoicing or double charges during network retries.
4. **Resilience & Fault Isolation:** Network failures between Northbound and CMS or Southbound are handled via retry policies with exponential backoff and dead-letter queue (DLQ) tables.

---

## 3. Module Breakdown: Frontend & Backend

### 3.1 Frontend Modules (React.js with TypeScript)

```
src/
├── app/
│   ├── routes.tsx                    # React Router configuration
│   └── store.ts                      # Zustand / Redux state store
├── shared/
│   ├── components/                   # Buttons, Modals, Tables, Badge, Inputs
│   ├── hooks/                        # useAuth, useWebSocket, useDebounce
│   ├── services/                     # Axios instance, interceptors, error handler
│   └── types/                        # Common DTO interfaces
└── modules/
    ├── auth/                         # Login, Password Reset, Token Refresh, Profile
    ├── stations/                     # Site hierarchy, Interactive Map, Connector Grid
    │   ├── components/               # StationCard, ConnectorStatusBadge, SiteMap
    │   ├── pages/                    # SitesListPage, StationDetailPage
    │   └── services/                 # stationApi.ts
    ├── sessions/                     # Live charging sessions, start/stop commands
    │   ├── components/               # ActiveSessionRow, TelemetryLiveChart, RemoteActionModal
    │   ├── pages/                    # LiveSessionsPage, SessionHistoryPage, SessionDetailPage
    │   └── services/                 # sessionApi.ts
    ├── fleets/                       # Fleet accounts, vehicle registry, driver assignments
    │   ├── components/               # FleetQuotaCard, VehicleTable, DriverAssignmentModal
    │   ├── pages/                    # FleetsListPage, FleetDetailPage, VehicleRegistryPage
    │   └── services/                 # fleetApi.ts
    ├── analytics/                    # Energy graphs, uptime metrics, utilization heatmaps
    │   ├── components/               # EnergyDispensedChart, PeakPowerGauge, UtilizationHeatmap
    │   ├── pages/                    # OperationalDashboardPage, ReportsExportPage
    │   └── services/                 # analyticsApi.ts
    └── finance/                      # Billing viewer, invoice status, reconciliation audit
        ├── components/               # InvoiceStatusBadge, SettlementSummaryTable
        ├── pages/                    # InvoicesPage, InvoiceDetailPage
        └── services/                 # financeApi.ts
```

### 3.2 Backend Modules (Java Spring Boot)

```
com.orelse.evmobility/
├── config/                           # SecurityConfig, CorsConfig, AsyncConfig, SwaggerConfig
├── security/                         # JwtTokenProvider, JwtAuthFilter, UserPrincipal, CustomUserDetailsService
├── common/
│   ├── entity/BaseEntity.java        # UUID, createdAt, updatedAt, version (Optimistic Lock)
│   ├── exception/                    # GlobalExceptionHandler, ResourceNotFoundException, SessionException
│   └── response/                     # ApiResponse<T>, PageResponse<T>, ErrorResponse
├── modules/
│   ├── auth/                         # User, Role, AuthController, AuthService, AuthRepository
│   ├── station/                      # Site, Charger, Connector, TariffPlan
│   │   ├── controller/               # SiteController, ChargerController, ConnectorController
│   │   ├── service/                  # SiteService, ChargerService, ConnectorService
│   │   └── repository/               # SiteRepository, ChargerRepository, ConnectorRepository
│   ├── session/                      # ChargingSession, SessionStateMachine
│   │   ├── controller/               # SessionController
│   │   ├── service/                  # SessionService, SessionOrchestrationService
│   │   └── repository/               # SessionRepository
│   ├── telemetry/                    # MeterReading entity, high-throughput batch ingestion
│   │   ├── controller/               # TelemetryController
│   │   ├── service/                  # TelemetryIngestionService, EnergyAggregationService
│   │   └── repository/               # MeterReadingRepository
│   ├── fleet/                        # Fleet, Vehicle, FleetDriver, DriverVehicleAssignment
│   │   ├── controller/               # FleetController, VehicleController, DriverController
│   │   ├── service/                  # FleetService, VehicleService, DriverService
│   │   └── repository/               # FleetRepository, VehicleRepository, DriverRepository
│   └── analytics/                    # Dashboard aggregations, real-time KPIs, CSV/PDF exporters
│       ├── controller/               # DashboardController, ReportController
│       └── service/                  # DashboardService, ReportExportService
└── integration/
    ├── cms/                          # Adapter for Existing CMS
    │   ├── client/                   # CmsRestClient (Remote Start, Stop, Unlock, Reset)
    │   ├── controller/               # CmsWebhookController (StatusNotification, MeterValues, SessionEvents)
    │   ├── dto/                      # CmsRemoteStartRequest, CmsStatusNotificationDto, CmsMeterValueDto
    │   └── mapper/                   # CmsPayloadMapper
    └── finance/                      # Adapter for Southbound Finance
        ├── client/                   # SouthboundFinanceClient (CreateInvoice, QuerySettlement, Refund)
        ├── controller/               # FinanceWebhookController (PaymentStatusCallback, SettlementCallback)
        ├── dto/                      # FinanceInvoiceRequestDto, FinancePaymentCallbackDto
        └── mapper/                   # FinancePayloadMapper
```

---

## 4. Database Entities & Relationships

### 4.1 Comprehensive Entity Relationship Diagram (15 Domain Entities)

```mermaid
erDiagram
    ROLES ||--o{ USERS : "assigned to"
    SITES ||--|{ STATIONS : "contains"
    STATIONS ||--|{ CHARGERS : "contains"
    CHARGERS ||--|{ CONNECTORS : "has"
    TARIFF_REFERENCES ||--o{ CONNECTORS : "applies to"
    
    USERS ||--o{ FLEETS : "manages"
    USERS ||--o{ CHARGING_SESSIONS : "initiates"

    FLEETS ||--|{ FLEET_VEHICLES : "owns/assigns"
    VEHICLES ||--|{ FLEET_VEHICLES : "assigned to"
    
    FLEETS ||--o{ CHARGING_SESSIONS : "billed to"
    VEHICLES ||--o{ CHARGING_SESSIONS : "charges"
    CHARGERS ||--o{ CHARGING_SESSIONS : "hosts"
    CONNECTORS ||--o{ CHARGING_SESSIONS : "plugged into"

    CHARGING_SESSIONS ||--|{ METER_READINGS : "generates"
    CHARGERS ||--|{ METER_READINGS : "measures"
    CONNECTORS ||--|{ METER_READINGS : "transmits"

    CHARGING_SESSIONS ||--|| FINANCE_SYNCS : "synchronizes"
    CHARGING_SESSIONS ||--o{ INTEGRATION_OUTBOX : "emits events"
    INTEGRATION_ERRORS }o--|| CHARGERS : "references"
```

### 4.2 Database Schema Specifications

#### 1. `roles`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | Role unique ID |
| `name` | `VARCHAR(50)` | `NOT NULL, UNIQUE` | `ROLE_SUPER_ADMIN`, `ROLE_FLEET_MANAGER`, `ROLE_OPERATOR`, `ROLE_DRIVER` |
| `description` | `VARCHAR(255)` | `NULL` | Role purpose description |

#### 2. `users`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | User identifier |
| `email` | `VARCHAR(255)` | `NOT NULL, UNIQUE` | Login email |
| `password_hash` | `VARCHAR(255)` | `NOT NULL` | BCrypt encrypted hash |
| `full_name` | `VARCHAR(150)` | `NOT NULL` | Full name |
| `phone_number` | `VARCHAR(25)` | `NULL` | Phone |
| `role_id` | `UUID` | `NOT NULL, FK -> roles(id)` | Assigned system role |
| `status` | `VARCHAR(20)` | `NOT NULL, DEFAULT 'ACTIVE'` | `ACTIVE`, `INACTIVE`, `SUSPENDED` |

#### 3. `sites` (Physical Premises)
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | Site unique ID |
| `site_code` | `VARCHAR(50)` | `NOT NULL, UNIQUE` | Code (e.g. `SITE-BLR-01`) |
| `name` | `VARCHAR(200)` | `NOT NULL` | Site facility name |
| `address` | `TEXT` | `NOT NULL` | Street address |
| `city` | `VARCHAR(100)` | `NOT NULL` | City |
| `state` | `VARCHAR(100)` | `NOT NULL` | State |
| `postal_code` | `VARCHAR(20)` | `NOT NULL` | Postal code |
| `latitude` | `DECIMAL(10, 7)` | `NOT NULL` | Latitude coordinate |
| `longitude` | `DECIMAL(10, 7)` | `NOT NULL` | Longitude coordinate |
| `total_grid_capacity_kw` | `DECIMAL(8, 2)` | `NOT NULL` | Total site electrical transformer limit |
| `status` | `VARCHAR(20)` | `NOT NULL, DEFAULT 'ACTIVE'` | `ACTIVE`, `MAINTENANCE`, `OFFLINE` |

#### 4. `stations` (One Site contains multiple Stations)
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | Station unique ID |
| `site_id` | `UUID` | `NOT NULL, FK -> sites(id)` | Parent site |
| `station_code` | `VARCHAR(50)` | `NOT NULL, UNIQUE` | Code (e.g. `STN-BLR-01-A`) |
| `name` | `VARCHAR(150)` | `NOT NULL` | Station designation name |
| `zone_location` | `VARCHAR(100)` | `NULL` | Physical bay/canopy location |
| `station_type` | `VARCHAR(50)` | `NOT NULL` | `COMMERCIAL_FAST_CHARGING`, `DEPOT_OVERNIGHT` |
| `status` | `VARCHAR(20)` | `NOT NULL, DEFAULT 'ACTIVE'` | Operational status |

#### 5. `chargers` (One Station contains multiple Chargers)
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | Charger unique ID |
| `station_id` | `UUID` | `NOT NULL, FK -> stations(id)` | Parent station |
| `cms_charger_id` | `VARCHAR(100)` | `NOT NULL, UNIQUE` | **Hardware ID known to CMS** (e.g. `CP-BLR-101`) |
| `serial_number` | `VARCHAR(100)` | `NULL` | Manufacturer serial number |
| `vendor` | `VARCHAR(100)` | `NULL` | Brand (ABB, Delta, Schneider) |
| `model` | `VARCHAR(100)` | `NULL` | Hardware model |
| `firmware_version`| `VARCHAR(50)` | `NULL` | Firmware version |
| `max_power_output_kw`| `DECIMAL(8, 2)` | `NOT NULL` | Max kW power rating |
| `power_type` | `VARCHAR(10)` | `NOT NULL` | `AC`, `DC` |
| `connectivity_status`| `VARCHAR(20)` | `NOT NULL, DEFAULT 'OFFLINE'`| `ONLINE`, `OFFLINE`, `FAULTED` |
| `last_heartbeat_at`| `TIMESTAMPTZ` | `NULL` | Ping timestamp from CMS |

#### 6. `tariff_references`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | Tariff unique ID |
| `tariff_code` | `VARCHAR(50)` | `NOT NULL, UNIQUE` | Code (e.g. `TRF-DC-COMMERCIAL-01`) |
| `name` | `VARCHAR(100)` | `NOT NULL` | Tariff plan name |
| `currency` | `VARCHAR(3)` | `NOT NULL, DEFAULT 'INR'` | Currency code |
| `energy_rate_per_kwh`| `DECIMAL(10, 2)`| `NOT NULL` | Cost per kWh |
| `idle_fee_per_minute`| `DECIMAL(10, 2)`| `NOT NULL, DEFAULT 0.00` | Idle fee per minute |
| `grace_period_mins`| `INT` | `NOT NULL, DEFAULT 15` | Idle grace period |
| `is_active` | `BOOLEAN` | `NOT NULL, DEFAULT TRUE` | Active flag |

#### 7. `connectors` (One Charger contains multiple Connectors)
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | Connector unique ID |
| `charger_id` | `UUID` | `NOT NULL, FK -> chargers(id)` | Parent charger |
| `connector_index`| `INT` | `NOT NULL` | Physical connector index on EVSE (1, 2) |
| `type` | `VARCHAR(50)` | `NOT NULL` | `CCS2`, `TYPE_2`, `CHADEMO`, `GB_T` |
| `max_power_kw` | `DECIMAL(8, 2)` | `NOT NULL` | Max kW output limit |
| `current_status` | `VARCHAR(30)` | `NOT NULL, DEFAULT 'AVAILABLE'` | `AVAILABLE`, `PREPARING`, `CHARGING`, `SUSPENDED_EV`, `SUSPENDED_EVSE`, `FAULTED` |
| `tariff_reference_id`| `UUID` | `NULL, FK -> tariff_references(id)`| Active tariff reference |

#### 8. `fleets`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | Fleet unique ID |
| `fleet_code` | `VARCHAR(50)` | `NOT NULL, UNIQUE` | Code (e.g. `FLT-LOGIX-01`) |
| `company_name` | `VARCHAR(200)` | `NOT NULL` | B2B Corporate name |
| `tax_registration_no`| `VARCHAR(50)` | `NULL` | GSTIN / Tax identifier |
| `billing_model` | `VARCHAR(20)` | `NOT NULL` | `PREPAID`, `POSTPAID_MONTHLY` |
| `credit_limit` | `DECIMAL(12, 2)`| `NOT NULL, DEFAULT 0.00` | Approved credit ceiling |
| `current_balance`| `DECIMAL(12, 2)`| `NOT NULL, DEFAULT 0.00` | Ledger balance |
| `manager_user_id`| `UUID` | `NOT NULL, FK -> users(id)` | Fleet manager account |
| `status` | `VARCHAR(20)` | `NOT NULL, DEFAULT 'ACTIVE'` | `ACTIVE`, `SUSPENDED` |

#### 9. `vehicles`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | Vehicle unique ID |
| `license_plate` | `VARCHAR(50)` | `NOT NULL, UNIQUE` | License plate registration |
| `vin` | `VARCHAR(50)` | `NOT NULL, UNIQUE` | 17-character VIN |
| `make` | `VARCHAR(100)` | `NOT NULL` | Manufacturer (Tata, BYD, Tesla) |
| `model` | `VARCHAR(100)` | `NOT NULL` | Model name |
| `battery_capacity_kwh`| `DECIMAL(6, 2)`| `NOT NULL` | Battery pack capacity |
| `supported_connectors`| `VARCHAR(100)` | `NOT NULL` | Comma-separated connector compatibility |
| `rfid_tag` | `VARCHAR(100)` | `NULL, UNIQUE` | Physical RFID tag for tap-to-charge |
| `status` | `VARCHAR(20)` | `NOT NULL, DEFAULT 'ACTIVE'` | Operational status |

#### 10. `fleet_vehicles` (Vehicles may belong to fleets)
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | Fleet vehicle link ID |
| `fleet_id` | `UUID` | `NOT NULL, FK -> fleets(id)` | Owning fleet |
| `vehicle_id` | `UUID` | `NOT NULL, FK -> vehicles(id)` | Assigned vehicle |
| `assigned_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | Date assigned |
| `unassigned_at` | `TIMESTAMPTZ` | `NULL` | Date unassigned |
| `is_active` | `BOOLEAN` | `NOT NULL, DEFAULT TRUE` | Active assignment flag |
| `daily_charging_kwh_quota`| `DECIMAL(8, 2)`| `DEFAULT 120.00` | Daily charging limit |
| `notes` | `VARCHAR(255)` | `NULL` | Operational notes |

#### 11. `charging_sessions`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | Session unique ID |
| `session_code` | `VARCHAR(50)` | `NOT NULL, UNIQUE` | Code (e.g. `SES-20261124-0001`) |
| `charger_id` | `UUID` | `NOT NULL, FK -> chargers(id)` | **Relevant Charger reference** |
| `connector_id` | `UUID` | `NOT NULL, FK -> connectors(id)`| **Relevant Connector reference** |
| `cms_session_reference`| `VARCHAR(100)`| `NULL, UNIQUE` | **Unique external CMS session reference** |
| `user_id` | `UUID` | `NOT NULL, FK -> users(id)` | Initiating driver/operator |
| `vehicle_id` | `UUID` | `NULL, FK -> vehicles(id)` | Vehicle being charged |
| `fleet_id` | `UUID` | `NULL, FK -> fleets(id)` | Attributed fleet |
| `auth_method` | `VARCHAR(30)` | `NOT NULL` | `APP_REMOTE`, `RFID`, `AUTOCHARGE` |
| `status` | `VARCHAR(30)` | `NOT NULL` | `REQUESTED`, `STARTING`, `IN_PROGRESS`, `STOPPING`, `COMPLETED`, `FAILED`, `CANCELLED` |
| `start_time` | `TIMESTAMPTZ` | `NULL` | Confirmed charge start time |
| `stop_time` | `TIMESTAMPTZ` | `NULL` | Confirmed charge stop time |
| `start_meter_kwh`| `DECIMAL(12, 3)`| `NULL` | Opening meter reading from CMS |
| `stop_meter_kwh` | `DECIMAL(12, 3)`| `NULL` | Closing meter reading from CMS |
| `total_energy_kwh`| `DECIMAL(12, 3)`| `NOT NULL, DEFAULT 0.000` | Net energy dispensed |
| `peak_power_kw` | `DECIMAL(8, 2)` | `NOT NULL, DEFAULT 0.00` | Highest recorded power draw |
| `initial_soc_percent`| `DECIMAL(5, 2)` | `NULL` | Initial battery percentage |
| `final_soc_percent`| `DECIMAL(5, 2)` | `NULL` | Final battery percentage |
| `stop_reason` | `VARCHAR(50)` | `NULL` | `USER_STOP`, `VEHICLE_FULL`, `CMS_FAULT` |

#### 12. `meter_readings` (High-Throughput Telemetry)
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Telemetry sequence ID |
| `session_id` | `UUID` | `NOT NULL, FK -> charging_sessions(id)` | Parent charging session |
| `charger_id` | `UUID` | `NOT NULL, FK -> chargers(id)` | Physical charger measuring draw |
| `connector_id` | `UUID` | `NOT NULL, FK -> connectors(id)`| Physical connector transmitting current |
| `recorded_at` | `TIMESTAMPTZ` | `NOT NULL` | Timestamp from meter |
| `energy_meter_kwh`| `DECIMAL(12, 3)`| `NOT NULL` | Cumulative meter reading |
| `active_power_kw`| `DECIMAL(8, 2)` | `NOT NULL` | Instantaneous power draw |
| `current_amperage`| `DECIMAL(8, 2)` | `NULL` | Amps |
| `voltage` | `DECIMAL(8, 2)` | `NULL` | Volts |
| `soc_percent` | `DECIMAL(5, 2)` | `NULL` | Battery SoC % |

#### 13. `finance_syncs` (Maintains Finance synchronization without duplicating existing Finance records)
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | Finance sync ID |
| `session_id` | `UUID` | `NOT NULL, UNIQUE, FK -> charging_sessions(id)`| Link to session |
| `finance_transaction_ref`| `VARCHAR(100)`| `NULL, UNIQUE` | **External transaction reference from Finance** |
| `finance_invoice_ref`| `VARCHAR(100)`| `NULL, UNIQUE` | **External invoice reference from Finance** |
| `sync_status` | `VARCHAR(30)` | `NOT NULL, DEFAULT 'PENDING'` | `PENDING`, `SYNCED`, `FAILED`, `RECONCILED` |
| `total_amount_billed`| `DECIMAL(10, 2)`| `NOT NULL` | Total amount communicated to Finance |
| `currency` | `VARCHAR(3)` | `NOT NULL, DEFAULT 'INR'` | Currency code |
| `idempotency_key` | `VARCHAR(100)` | `NOT NULL, UNIQUE` | Unique idempotency token |
| `sync_attempts` | `INT` | `NOT NULL, DEFAULT 0` | Retry counter |
| `last_synced_at` | `TIMESTAMPTZ` | `NULL` | Successful sync timestamp |
| `last_error_message`| `TEXT` | `NULL` | Failure message if sync failed |

#### 14. `integration_outbox` (Stores events awaiting delivery to Finance)
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | Outbox event ID |
| `aggregate_type` | `VARCHAR(50)` | `NOT NULL` | `CHARGING_SESSION`, `BILLING_RECORD` |
| `aggregate_id` | `VARCHAR(100)` | `NOT NULL` | Entity UUID |
| `event_type` | `VARCHAR(50)` | `NOT NULL` | `SESSION_BILLED`, `REFUND_REQUESTED` |
| `payload` | `TEXT` | `NOT NULL` | JSON serialized message |
| `destination` | `VARCHAR(50)` | `NOT NULL, DEFAULT 'SOUTHBOUND_FINANCE'`| Destination system |
| `status` | `VARCHAR(30)` | `NOT NULL, DEFAULT 'PENDING'` | `PENDING`, `IN_FLIGHT`, `PUBLISHED`, `FAILED` |
| `retry_count` | `INT` | `NOT NULL, DEFAULT 0` | Current retry count |
| `max_retries` | `INT` | `NOT NULL, DEFAULT 5` | Maximum retry limit |
| `next_retry_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | Next delivery timestamp |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | Event creation timestamp |
| `processed_at` | `TIMESTAMPTZ` | `NULL` | Final dispatch timestamp |

#### 15. `integration_errors` (Records failed integration attempts)
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY, DEFAULT gen_random_uuid()` | Error incident ID |
| `target_system` | `VARCHAR(50)` | `NOT NULL` | `CMS`, `SOUTHBOUND_FINANCE` |
| `operation_name`| `VARCHAR(100)` | `NOT NULL` | `RemoteStartTransaction`, `CreateInvoice` |
| `reference_id` | `VARCHAR(100)` | `NULL` | Reference ID (e.g. `SES-20261124-0001`) |
| `error_code` | `VARCHAR(50)` | `NULL` | External error code |
| `error_message` | `TEXT` | `NOT NULL` | Detailed failure reason |
| `stack_trace` | `TEXT` | `NULL` | Exception stack trace |
| `request_payload`| `TEXT` | `NULL` | Outbound request payload for inspection |
| `response_payload`| `TEXT` | `NULL` | Inbound error response from external system |
| `occurred_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | Timestamp of incident |
| `resolved` | `BOOLEAN` | `NOT NULL, DEFAULT FALSE` | Operational resolution flag |
| `resolved_at` | `TIMESTAMPTZ` | `NULL` | Resolution timestamp |
| `resolution_notes`| `TEXT` | `NULL` | Operator resolution notes |

---

## 5. REST API Specifications

All endpoints follow standard REST principles, return JSON, and utilize a unified response structure:

```json
{
  "success": true,
  "timestamp": "2026-11-24T14:35:00Z",
  "data": { ... },
  "error": null
}
```

### 5.1 Authentication & IAM (`/api/v1/auth`)
| Method | Path | Auth / Role | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/login` | Public | Authenticates credentials; returns JWT accessToken & refreshToken |
| `POST` | `/api/v1/auth/refresh` | Public | Refreshes expired accessToken using valid refreshToken |
| `GET` | `/api/v1/auth/profile` | Authenticated | Retrieves authenticated user profile & permissions |

### 5.2 Charging Sites, Stations & Connectors (`/api/v1/sites`, `/api/v1/chargers`, `/api/v1/connectors`)
| Method | Path | Auth / Role | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/sites` | Authenticated | List all sites (supports geo-distance, city, and status filtering) |
| `POST` | `/api/v1/sites` | `SUPER_ADMIN` | Register a new charging site |
| `GET` | `/api/v1/sites/{id}` | Authenticated | Site details including total power capacity and charger list |
| `GET` | `/api/v1/chargers` | Authenticated | List chargers with live connectivity status (paged) |
| `GET` | `/api/v1/chargers/{id}` | Authenticated | Charger details, connectors, and CMS hardware info |
| `GET` | `/api/v1/connectors/{id}/status`| Authenticated | Live connector status (`AVAILABLE`, `CHARGING`, etc.) |

### 5.3 Charging Session Orchestration (`/api/v1/sessions`)
| Method | Path | Auth / Role | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/sessions/start` | `DRIVER`, `OPERATOR`, `ADMIN` | Initiates a remote charging session on a connector |
| `POST` | `/api/v1/sessions/{id}/stop`| `DRIVER`, `OPERATOR`, `ADMIN` | Commands a stop for an active session |
| `POST` | `/api/v1/sessions/{id}/unlock`| `OPERATOR`, `ADMIN` | Emergency connector unlock command via CMS |
| `GET` | `/api/v1/sessions/active` | `OPERATOR`, `ADMIN`, `FLEET_MGR` | Real-time active sessions feed with live telemetry |
| `GET` | `/api/v1/sessions/{id}` | Authenticated | Detailed session summary (meter readings, graph, bill status) |
| `GET` | `/api/v1/sessions` | Authenticated | Historical session list with filters (date range, fleet, user, site) |

### 5.4 CMS Integration Inbound Webhooks (`/api/v1/integration/cms`)
| Method | Path | Security | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/integration/cms/status-notification`| HMAC / Secret Token | Charger/Connector status changes (e.g. `Available` -> `Preparing`) |
| `POST` | `/api/v1/integration/cms/meter-values` | HMAC / Secret Token | Streaming meter readings (power, energy, voltage, SoC) |
| `POST` | `/api/v1/integration/cms/session-event` | HMAC / Secret Token | Hardware start/stop confirmation events from physical EVSE |

### 5.5 Fleet & Vehicle Operations (`/api/v1/fleets`, `/api/v1/vehicles`, `/api/v1/drivers`)
| Method | Path | Auth / Role | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/fleets` | `SUPER_ADMIN` | List all corporate fleets |
| `GET` | `/api/v1/fleets/{id}` | `FLEET_MGR`, `ADMIN` | Fleet profile, balance, limits, and vehicle roster |
| `POST` | `/api/v1/fleets/{id}/vehicles` | `FLEET_MGR`, `ADMIN` | Register a new vehicle under fleet |
| `GET` | `/api/v1/fleets/{id}/sessions` | `FLEET_MGR`, `ADMIN` | Charging session history for fleet vehicles |
| `POST` | `/api/v1/fleets/{id}/drivers` | `FLEET_MGR`, `ADMIN` | Add driver, assign RFID tags and quotas |

### 5.6 Operational Dashboards & Analytics (`/api/v1/analytics`, `/api/v1/reports`)
| Method | Path | Auth / Role | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/analytics/realtime-kpi` | `OPERATOR`, `ADMIN` | Active sessions, total current kW draw, online charger ratio |
| `GET` | `/api/v1/analytics/energy-trends` | `ADMIN`, `FLEET_MGR`| Historical consumption (daily/weekly/monthly kWh dispensed) |
| `GET` | `/api/v1/analytics/utilization` | `OPERATOR`, `ADMIN` | Station utilization heatmap & peak occupancy hours |
| `POST` | `/api/v1/reports/export` | `ADMIN`, `FLEET_MGR`| Generates asynchronous CSV/PDF report download |

### 5.7 Finance Integration Inbound & Outbound (`/api/v1/integration/finance`)
| Method | Path | Security | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/integration/finance/payment-callback`| HMAC / Secret Token | Southbound notifies Northbound that an invoice was paid |
| `POST` | `/api/v1/integration/finance/refund-callback` | HMAC / Secret Token | Southbound confirms refund execution |
| `GET` | `/api/v1/finance/invoices/{sessionId}` | Authenticated | Returns invoice details and live payment status from Southbound |

---

## 6. Communication Flows: Northbound, CMS & Southbound Finance

### 6.1 Flow 1: Remote Charging Session Initiation & Live Telemetry

```mermaid
sequenceDiagram
    autonumber
    actor Driver as EV Driver / Operator
    participant NB as Northbound Core (Spring Boot)
    participant CMS as Existing CMS
    participant EVSE as Physical EV Charger

    Driver->>NB: POST /api/v1/sessions/start (connectorId, vehicleId)
    NB->>NB: Validate Connector Status (Must be AVAILABLE or PREPARING)
    NB->>NB: Check Driver / Fleet Quota & Balance
    NB->>NB: Create Session (Status = STARTING)
    NB->>CMS: POST /api/v1/cms/remote-start (cmsChargerId, connectorIndex, idTag)
    CMS->>EVSE: OCPP RemoteStartTransaction.req
    EVSE-->>CMS: OCPP RemoteStartTransaction.conf (Accepted)
    CMS-->>NB: HTTP 200 OK (Accepted)
    NB-->>Driver: HTTP 200 (Session Created, STARTING)

    Note over EVSE,CMS: Cable plugged in & lock engaged
    EVSE->>CMS: OCPP StartTransaction.req (meterStart, timestamp)
    CMS->>NB: POST /api/v1/integration/cms/session-event (START, transactionId, meterStart)
    NB->>NB: Transition Session to IN_PROGRESS (start_meter_kwh, start_time)

    loop Charging Telemetry (Every 10-60s)
        EVSE->>CMS: OCPP MeterValues.req (Power, Wh, SoC)
        CMS->>NB: POST /api/v1/integration/cms/meter-values (transactionId, powerKw, energyKwh, soc)
        NB->>NB: Ingest to meter_readings table & Broadcast via SSE/WebSocket
        NB-->>Driver: Live Telemetry Update (Mobile/Web UI)
    end
```

### 6.2 Flow 2: Session Completion, Invoicing & Settlement

```mermaid
sequenceDiagram
    autonumber
    actor Driver as EV Driver / Vehicle Full
    participant NB as Northbound Core (Spring Boot)
    participant CMS as Existing CMS
    participant EVSE as Physical EV Charger
    participant SB as Southbound Finance Platform

    Driver->>NB: POST /api/v1/sessions/{id}/stop
    NB->>CMS: POST /api/v1/cms/remote-stop (cmsChargerId, cmsTransactionId)
    CMS->>EVSE: OCPP RemoteStopTransaction.req
    EVSE->>EVSE: Terminate Current & Unlock Connector
    EVSE-->>CMS: OCPP StopTransaction.req (meterStop, stopReason, timestamp)
    CMS-->>NB: POST /api/v1/integration/cms/session-event (STOP, meterStop, reason)

    NB->>NB: Calculate: totalEnergy = stopMeter - startMeter
    NB->>NB: Calculate: energyCharge, idleCharge, totalAmount
    NB->>NB: Update Session -> COMPLETED
    NB->>NB: Create session_billing_record (Status = PENDING, Generate Idempotency-Key)

    NB->>SB: POST /api/v1/invoices (idempotencyKey, sessionId, fleetId, amount, itemizedList)
    SB-->>NB: HTTP 201 Created (invoiceId = INV-9042, status = INVOICED)
    NB->>NB: Update session_billing_record (Status = INVOICED, southbound_invoice_id)

    alt Direct Customer / Payment Gateway
        SB->>SB: Process Payment Gateway (Card/UPI)
        SB->>NB: POST /api/v1/integration/finance/payment-callback (invoiceId, paymentId, status = PAID)
        NB->>NB: Update session_billing_record (Status = PAID)
    else Fleet B2B Postpaid
        SB->>SB: Debit Fleet Credit Line & Record Ledger Entry
        SB->>NB: POST /api/v1/integration/finance/payment-callback (invoiceId, status = PAID)
        NB->>NB: Update session_billing_record (Status = PAID)
    end
```

### 6.3 Flow 3: Financial Reconciliation & Discrepancy Handling

```mermaid
sequenceDiagram
    autonumber
    participant NB as Northbound Core
    participant SB as Southbound Finance

    Note over NB,SB: Daily Scheduled Reconciliation Job (e.g., 01:00 AM)
    NB->>NB: Aggregate all sessions marked COMPLETED in previous 24h
    NB->>SB: POST /api/v1/finance/reconciliation/batch-query (date, sessionCount, totalEnergyKwh, totalAmount)
    SB->>SB: Compare Northbound Totals against Southbound Invoiced & Collected Totals
    SB-->>NB: Reconciliation Report (matchedRecords[], discrepancies[])
    
    alt Discrepancy Found (e.g. Session marked Completed in NB but Invoice Failed in SB)
        NB->>NB: Flag session_billing_record as DISCREPANCY
        NB->>NB: Trigger Alert to Operations & Admin Dashboard
        NB->>SB: Trigger Idempotent Re-dispatch or Adjustment Request
    else Clean Match
        NB->>NB: Mark all batch records as MATCHED
    end
```

---

## 7. External API Documentation Prerequisites

Before initiating the implementation of the integration adapters, the following external API documentation and integration specifications must be obtained:

### 7.1 Existing CMS API Documentation Needed
1. **API Protocol & Transport:**
   - REST API specification (OpenAPI / Swagger JSON or YAML).
   - Inbound Webhook vs Event Streaming (Kafka / RabbitMQ / HTTP Webhook).
2. **Charger Inventory & Status Synchronization:**
   - Endpoint for retrieving full charger inventory and connector topology (`GET /chargers`, `GET /connectors`).
   - Format of charger connectivity updates (`Heartbeat`, `StatusNotification`).
3. **Remote Control Command Contracts:**
   - `RemoteStartTransaction` schema: parameter requirements (e.g., `chargerId`, `connectorId`, `idTag`, `chargingProfile`).
   - `RemoteStopTransaction` schema: parameter requirements (e.g., `transactionId`).
   - `UnlockConnector` and `Reset` (Soft/Hard) endpoints.
4. **Meter Values & Telemetry Stream Format:**
   - Exact payload structure of periodic meter updates (e.g., how active power `kW`, energy `Wh/kWh`, voltage, and battery `SoC %` are keyed).
   - Configured sampling frequency (e.g., every 10 seconds vs 60 seconds).
5. **Authentication & Security:**
   - Authentication scheme for calling CMS APIs (Bearer JWT, API Key, or Mutual TLS / mTLS).
   - Secret key verification mechanism for CMS webhooks pushed to Northbound.

### 7.2 Southbound Finance API Documentation Needed
1. **Invoice Generation API:**
   - Endpoint for invoice creation (`POST /invoices` or `POST /billing-events`).
   - Schema for itemized line items (Energy consumption charge, idle charging penalty, convenience fee, GST/VAT tax breakdown).
   - Mandatory client and fleet fields (Customer Tax ID, Billing Address, PO Number).
2. **Payment Processing & Gateway Webhooks:**
   - Schema for synchronous vs asynchronous payment capture.
   - Webhook payload for payment confirmation (`payment_id`, `invoice_id`, `gateway_fee`, `status`).
3. **Refund API:**
   - Endpoint schema to initiate full or partial refunds for interrupted or faulted sessions.
   - Turnaround SLA and refund webhook status payload.
   - Idempotency key conventions.
4. **Settlement & Revenue Sharing:**
   - How settlement rules are represented (e.g., CPO commission vs Site Host rent share).
5. **Reconciliation Feeds:**
   - Format of daily reconciliation files or query endpoints (e.g., REST reconciliation query vs CSV/MT940/CAMT feed).

---

## 8. Phased Development Roadmap

### Milestone Breakdown

| Phase | Milestone | Deliverables | Verification Criteria |
| :---: | :--- | :--- | :--- |
| **1** | **Foundation & Domain Modeling** | - Spring Boot 3 & PostgreSQL project scaffolding<br>- Spring Data JPA entities, flyway/liquibase migrations<br>- Spring Security & stateless JWT authentication<br>- React 18 + TypeScript skeleton with router and layout | - Database tables created with correct foreign keys & indexes<br>- Admin and Driver JWT authentication tests pass |
| **2** | **CMS Integration & Session Engine** | - CMS REST client adapter (Remote Start, Stop, Unlock)<br>- CMS Webhook receivers (StatusNotification, SessionEvents)<br>- Charging session state machine (`REQUESTED` to `COMPLETED`) | - Unit tests for all session state transitions<br>- Mock CMS responds to RemoteStart and updates connector status |
| **3** | **Telemetry Ingestion & Metering** | - High-throughput meter reading ingestion API<br>- Time-series partitioning on `meter_readings`<br>- Net energy (`kWh`) and peak power (`kW`) aggregation service<br>- Server-Sent Events (SSE) / WebSocket live broadcast to UI | - Ingestion benchmark: 1,000 meter readings/second without latency spikes<br>- Frontend live telemetry chart renders real-time kW & SoC curve |
| **4** | **Fleet & Vehicle Operations** | - Fleet CRUD, vehicle registry, driver allocation<br>- RFID card mapping and charging quota rules engine<br>- Fleet operator dashboard views in React | - Driver validation respects assigned fleet daily kWh quota<br>- Vehicle connector compatibility check prevents mismatched charging |
| **5** | **Southbound Finance Integration** | - Southbound REST client (Invoice generation, payment queries)<br>- Finance webhook receiver (Payment confirmations, refunds)<br>- Idempotency enforcement engine<br>- Daily automated financial reconciliation job | - 100% of completed sessions generate an idempotent invoice payload<br>- Reconciliation job flags simulated discrepancies accurately |
| **6** | **Dashboards, Reporting & UI Polishing** | - Executive operational dashboard (Uptime, energy, revenue)<br>- Station utilization heatmaps and connector status cards<br>- Exportable reporting engine (CSV/PDF) | - Dashboard loads aggregated metrics in < 500ms<br>- Responsive UI tested across desktop and tablet viewports |
| **7** | **End-to-End Verification & Hardening** | - Integrated end-to-end tests (Driver Request -> CMS Start -> Telemetry Stream -> Stop -> Southbound Invoice -> Payment Match)<br>- Security audit (OWASP, JWT expiration, CORS)<br>- CI/CD pipeline and containerization (Docker) | - 100% passing automated integration tests<br>- Zero high/critical security scan vulnerabilities |

---

## 9. Key Decisions & Approval Checkpoint

Before generating code and scaffolding the project, please review and approve the following design decisions:

1. **Architecture Style:** Clean Modular Monolith in Spring Boot 3 (recommended for rapid development, transaction integrity across sessions and fleets, and operational simplicity) vs Microservices.
2. **CMS Protocol Assumption:** Assumed the Existing CMS exposes a REST API for remote commands and supports HTTP Webhooks for pushing status/meter readings. *(If the CMS only uses Kafka/RabbitMQ or direct OCPP, we will adjust the adapter).*
3. **Database Telemetry Strategy:** PostgreSQL partitioned tables for meter values. *(If telemetry volume exceeds 50 million rows/month, we can easily adopt the TimescaleDB extension on PostgreSQL).*
4. **Finance Disconnect Handling:** Outbox pattern with automatic retries for Southbound invoice creation when Finance is temporarily unavailable.
