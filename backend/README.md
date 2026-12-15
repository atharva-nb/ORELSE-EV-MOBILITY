# ORELSE EV Mobility — Backend (Spring Boot 3)

Enterprise backend for the **ORELSE EV Mobility** platform, providing centralized management for EV charging sites, chargers/EVSEs, connectors, live charging sessions, high-frequency telemetry, B2B fleets, vehicle allocation, energy management, and Southbound Finance integration.

---

## 1. Technology Stack

- **Framework**: Java Spring Boot 3.3.5
- **Java Version**: Java 21 LTS
- **Build Tool**: Apache Maven
- **Database**: PostgreSQL 15+ (with Flyway database migrations)
- **ORM**: Spring Data JPA & Hibernate
- **Security**: Spring Security 6 with stateless JJWT (`io.jsonwebtoken 0.12.6`)
- **API Documentation**: Springdoc OpenAPI 3 / Swagger UI (`springdoc-openapi 2.6.0`)
- **Validation**: Jakarta Bean Validation (`spring-boot-starter-validation`)
- **Boilerplate Reduction**: Project Lombok

---

## 2. Layered Architecture & Module Breakdown

The project follows a clean, modular monolith design organized by domain feature:

```
src/main/java/com/orelse/evmobility/
├── config/                  # SecurityConfig, OpenApiConfig, CorsConfig
├── security/                # JwtTokenProvider, JwtAuthFilter, UserPrincipal, CustomUserDetailsService
├── exception/               # GlobalExceptionHandler, ErrorResponse, custom exceptions
├── common/                  # BaseEntity (UUID, timestamps, @Version), ApiResponse, PageResponse
├── integration/
│   ├── cms/                 # CMS Client, MockCmsAdapter, Webhook receivers (Status, MeterValues, SessionEvents)
│   └── finance/             # Southbound Finance Client, MockSouthboundFinanceAdapter, Payment Callbacks
└── modules/
    ├── auth/                # Authentication, Registration, JWT Refresh, Profile
    ├── dashboard/           # Executive KPIs, Charger Uptime, Real-time Power, Station Occupancy
    ├── sites/               # Charging premises, Geo-coordinates, Total Grid Capacity
    ├── chargers/            # EVSE hardware, Connectors, Tariff Plans (Energy rates & Idle fees)
    ├── sessions/            # Charging Session state machine, Start/Stop orchestration
    ├── meterreadings/       # High-frequency telemetry ingestion, Peak power tracking
    ├── vehicles/            # Vehicle registry, Make/Model, VIN, Battery Capacity, RFID tag
    ├── fleets/              # Corporate B2B Fleet accounts, Credit limits, Driver quotas
    ├── energymanagement/    # Site power draw, Electrical headroom, Grid capacity utilization
    ├── finance/             # Session billing records, Tax invoices, Refund processing
    └── reports/             # Energy consumption audits, Fleet utilization summaries
```

---

## 3. Database Migrations (Flyway)

Database migrations run automatically on startup via Flyway:

1. **`V1__initial_schema.sql`**: Creates tables for `users`, `charging_sites`, `chargers`, `tariff_plans`, `connectors`, `fleets`, `vehicles`, `fleet_drivers`, `charging_sessions`, `meter_readings`, and `session_billing_records` with appropriate indexes and foreign keys.
2. **`V2__seed_initial_data.sql`**: Seeds default roles, sample charging site (`SITE-BLR-01`), 2 chargers (`CP-BLR-101`, `CP-BLR-102`), 4 connectors, tariff plans, sample fleet (`FLT-LOGIX-01`), vehicles, and users.

### Default Seed Credentials

All seed accounts use the password: `password123`

| Role | Email | Description |
| :--- | :--- | :--- |
| `SUPER_ADMIN` | `admin@orelse.com` | Full administrative control |
| `FLEET_MANAGER`| `fleetmgr@logix.com`| Manages fleet vehicles and drivers |
| `OPERATOR` | `operator@orelse.com` | Manages stations, chargers, and session overrides |
| `DRIVER` | `driver@logix.com` | Initiates and stops charging sessions |

---

## 4. External Integrations: Clearly Marked Mock Adapters

In compliance with the project specifications, **no fake integrations** are used. Instead, explicitly labeled mock adapters simulate external dependencies pending official API specifications:

1. **`MockCmsAdapter` (`com.orelse.evmobility.integration.cms.adapter`)**:
   - Implements `CmsClient`
   - Simulates `RemoteStartTransaction`, `RemoteStopTransaction`, `UnlockConnector`, and `Reset`
   - Logs simulated transactions and returns accepted status
   - Enabled via property: `app.integration.cms.mode=mock`

2. **`MockSouthboundFinanceAdapter` (`com.orelse.evmobility.integration.finance.adapter`)**:
   - Implements `SouthboundFinanceClient`
   - Simulates tax invoice creation with unique `Idempotency-Key` headers
   - Simulates customer refunds and ledger posting
   - Enabled via property: `app.integration.finance.mode=mock`

---

## 5. Running the Application

### Prerequisites
- JDK 21 or compatible LTS
- PostgreSQL 15+ running on `localhost:5432` with database `orelse_ev_mobility`

### Configuration
Update `src/main/resources/application-dev.yml` or set environment variables:
```bash
export SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/orelse_ev_mobility
export SPRING_DATASOURCE_USERNAME=postgres
export SPRING_DATASOURCE_PASSWORD=postgres
```

### Build & Run
```bash
# Using Maven
mvn clean spring-boot:run

# Or using the Maven Wrapper (Windows)
mvnw.cmd clean spring-boot:run
```

---

## 6. API Documentation (Swagger / OpenAPI)

Once the application is running, access the interactive Swagger UI:
- **Swagger UI**: [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- **OpenAPI JSON**: [http://localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs)

### Core REST API Endpoints Overview

| Domain | Method | Endpoint | Description |
| :--- | :--- | :--- | :--- |
| **Auth** | `POST` | `/api/v1/auth/login` | Login and obtain JWT tokens |
| **Auth** | `POST` | `/api/v1/auth/refresh` | Refresh access token |
| **Sites** | `GET` | `/api/v1/sites` | List charging sites with filters |
| **Sites** | `POST` | `/api/v1/sites` | Register new site (Admin) |
| **Chargers** | `GET` | `/api/v1/chargers` | List chargers and status |
| **Connectors**| `PATCH` | `/api/v1/connectors/{id}/status` | Update connector status |
| **Sessions** | `POST` | `/api/v1/sessions/start` | Remote start charging session |
| **Sessions** | `POST` | `/api/v1/sessions/{id}/stop` | Stop session & dispatch invoice |
| **Sessions** | `GET` | `/api/v1/sessions/{id}/live` | Real-time session telemetry |
| **Telemetry**| `POST` | `/api/v1/meter-readings` | Ingest meter reading stream |
| **Fleets** | `POST` | `/api/v1/fleets` | Register corporate fleet |
| **Vehicles** | `POST` | `/api/v1/vehicles` | Register vehicle & RFID tag |
| **Energy** | `GET` | `/api/v1/energy/overview` | Network grid capacity & load |
| **Dashboard** | `GET` | `/api/v1/dashboard/kpis` | Executive KPIs & uptime |
| **Finance** | `GET` | `/api/v1/finance` | List session billing records |
| **Reports** | `POST` | `/api/v1/reports/energy` | Generate energy audit report |
| **CMS Hook** | `POST` | `/api/v1/integration/cms/meter-values` | Inbound CMS meter stream |
| **Finance Hook** | `POST` | `/api/v1/integration/finance/payment-callback` | Inbound payment callback |
