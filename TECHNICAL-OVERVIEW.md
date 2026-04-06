# PreLab FHIR Server — Technical Overview

---

## Overview

This document describes the architecture, design decisions, and implementation of the **PreLab FHIR Server** — a private, self-hosted FHIR R4 server built for the PreLab pathology collection centre application.

> **Key Principle:** This is **not** a public or shared FHIR server. All patient data is private and stored on infrastructure under our control. No third-party FHIR hosting services (e.g., `hapi.fhir.org`) are used.

---

## Why We Host Our Own FHIR Server

A common shortcut in FHIR development is to use a free public test server such as `hapi.fhir.org`. **We explicitly chose not to do this.** The reasons are:

| Concern | Public Server | Our Server |
|---|---|---|
| **Data privacy** | Anyone on the internet can read/write | Private, no external access |
| **Patient data** | ❌ Not suitable for real data | ✅ Under our control |
| **Persistence** | Wiped periodically | Persistent (configurable) |
| **Australian Privacy Act** | ❌ Non-compliant | ✅ Compliant path |
| **NATA audit logging** | ❌ Not available | ✅ Configurable in HAPI |
| **Configuration** | ❌ Shared, fixed | ✅ Fully customisable |

Think of it like the difference between a public demo SQL Server that Microsoft hosts for anyone to try, versus your organisation's own SQL Server instance behind your firewall. Same software — completely different deployment.

---

## Technology Stack

| Component | Technology | Purpose |
|---|---|---|
| **FHIR Server** | [HAPI FHIR JPA Server](https://hapifhir.io/) (`hapiproject/hapi:latest`) | Core FHIR R4 engine |
| **Database (dev)** | H2 (embedded) | Zero-config dev database, bundled inside HAPI |
| **Database (prod)** | SQL Server (planned) | Persistent production storage |
| **Container Runtime** | Docker / Docker Compose | Isolated, reproducible deployment |
| **FHIR Version** | R4 (4.0.1) | Current stable FHIR standard |
| **Australian Profiles** | AU Core 1.0.0, AU eRequesting 1.0.0 | Australian FHIR compliance |

---

## Standards Compliance

### FHIR R4

The server implements **HL7 FHIR Release 4 (R4)**, the current stable international standard for healthcare data exchange. FHIR defines a REST API with standardised resource types (Patient, Practitioner, ServiceRequest, etc.) and a common JSON/XML format.

### Australian FHIR Profiles

Two Australian FHIR Implementation Guides are loaded into the server:

#### AU Core 1.0.0

- Published by **HL7 Australia**
- Defines the **minimum constraints** on FHIR resources for Australian use
- Covers Australian identifiers: IHI (Individual Healthcare Identifier), Medicare numbers, HPI-I (Healthcare Provider Identifier – Individual), HPI-O
- Profiles loaded: `au-core-patient`, `au-core-practitioner`, `au-core-organization`, `au-core-location`, and others

#### AU eRequesting 1.0.0

- Published by **HL7 Australia**
- Defines FHIR profiles for **electronic requesting** (pathology, radiology)
- Covers `ServiceRequest`, `ActivityDefinition`, and supporting resources for lab test ordering
- Directly relevant to PreLab's pathology collection workflow

These profiles are cached locally in `.au-profiles-cache/` and loaded into the server via `scripts/load-au-profiles.sh` — no external downloads are required at runtime.

---

## Architecture

```
┌──────────────────────────────────────────────────────────┐
│  PLS Database                                            │
│  (Laboratory Information System)                         │
│  • DB triggers fire on new/updated records               │
└─────────────────────────┬────────────────────────────────┘
                          │ DB trigger events
                          ▼
┌──────────────────────────────────────────────────────────┐
│  Mirth Connect                                           │
│  Integration Engine                                      │
│  • Polls / receives PLS DB trigger events                │
│  • Transforms PLS data → FHIR R4 resources               │
│  • POSTs resources to HAPI FHIR                          │
└─────────────────────────┬────────────────────────────────┘
                          │ FHIR R4 REST (PUT/POST)
                          ▼
┌──────────────────────────────────────────────────────────┐
│  HAPI FHIR JPA Server                                    │
│  Port 8090 — R4, JSON, CORS enabled                      │
│  AU Core + AU eRequesting profiles loaded                │
│  Embedded H2 (dev) / SQL Server (prod)                   │
└─────────────────────────┬────────────────────────────────┘
                          │ FHIR R4 REST (GET / search)
                          ▼
┌──────────────────────────────────────────────────────────┐
│  PreLab (React/TypeScript SPA)                           │
│  • Patient search                                        │
│  • Practitioner lookup                                   │
│  • Collection centre (Location) search                   │
│  • Lab test (ActivityDefinition) catalogue               │
└──────────────────────────────────────────────────────────┘
```

### Data Flow Summary

1. **PLS** (the lab information system) fires database triggers when records change
2. **Mirth Connect** receives those events, transforms them into FHIR R4 resources, and POSTs them to the HAPI server
3. **HAPI FHIR** stores and validates the resources against AU Core / AU eRequesting profiles
4. **PreLab** (the React frontend) queries the HAPI server via standard FHIR REST API calls to display patient and test information

---

## Server Configuration

The server is configured via `hapi-config/application.yaml` and started with `docker-compose.yml`.

### Key settings

```yaml
hapi:
  fhir:
    fhir_version: R4
    server_address: http://localhost:8090/fhir
    server_name: PreLab FHIR Server
    server_version: 1.0.0
```

### Port

The server is exposed on **port 8090** (mapped from HAPI's internal port 8080).

### Known Issues Resolved During Setup

| Issue | Cause | Fix applied |
|---|---|---|
| `APPLICATION FAILED TO START` — circular bean dependency | Spring Boot 2.6+ prohibits circular references by default; older HAPI versions depend on them | Added `spring.main.allow-circular-references: true` to `application.yaml` |
| Elasticsearch `Connection refused` errors | HAPI image bundles an ES REST client that Spring Boot auto-configures even when ES is not used | Excluded `ElasticsearchRestClientAutoConfiguration` via `spring.autoconfigure.exclude` |
| Flyway version warning (`H2 2.3 newer than tested`) | H2 bundled in the image is newer than the Flyway version bundled in the image | Non-fatal warning; safe to ignore in dev |

### Database: H2 (Development)

No external database is required for development. HAPI bundles an **H2 in-memory database** that initialises automatically on first start.

> ⚠️ **H2 data does not survive container restarts.** After each restart, seed data must be reloaded using `./scripts/seed.sh`. This is acceptable for development and prototyping.

### Database: SQL Server (Production — Planned)

When moving to production, the database will switch to **SQL Server**. The configuration is already documented in `hapi-config/application.yaml`:

```yaml
spring:
  datasource:
    url: jdbc:sqlserver://HOST:1433;databaseName=hapi_fhir
    driverClassName: com.microsoft.sqlserver.jdbc.SQLServerDriver
    username: <user>
    password: <password>
  jpa:
    properties:
      hibernate.dialect: org.hibernate.dialect.SQLServerDialect
```

> Note: the Microsoft SQL Server JDBC driver is not bundled in the HAPI image. A custom Docker image will be required to add the driver to the classpath.

---

## Seed Data

Five sample FHIR resources are included in `seed/` to support development and testing:

| File | Resource Type | Description |
|---|---|---|
| `patient.json` | `Patient` | AU Core Patient with IHI + Medicare |
| `practitioner.json` | `Practitioner` | AU Core Practitioner with HPI-I + provider number |
| `organization.json` | `Organization` | PreLab organisation |
| `location.json` | `Location` | Sample collection centre |
| `activity-definition-fbc.json` | `ActivityDefinition` | Full Blood Count lab test (AU eRequesting) |

Seed data is loaded by running:

```bash
./scripts/seed.sh
```

The script uses `PUT` (upsert) when a resource has an `id` field, so it is safe to run multiple times.

---

## Helper Scripts

| Script | Platform | Purpose |
|---|---|---|
| `scripts/seed.sh` | Mac/Linux/WSL | POST seed resources to HAPI |
| `scripts/health-check.sh` | Mac/Linux/WSL | Verify server health |
| `scripts/load-au-profiles.sh` | Mac/Linux/WSL | Load AU Core + AU eRequesting profiles |
| `scripts/load-au-profiles.py` | Windows (Python) | Windows equivalent of load-au-profiles.sh |

---

## Security Posture (Current vs Production)

### Current (Development)

- No authentication — localhost only
- No TLS — HTTP only
- H2 database — non-persistent
- ✅ Appropriate for the current prototyping phase

### Planned (Production)

The following will be added before any real patient data is used:

| Layer | Technology |
|---|---|
| **Authentication** | SMART on FHIR (OAuth2) — PreLab and Mirth Connect authenticate with tokens |
| **Transport Security** | HTTPS via reverse proxy (nginx or IIS) |
| **Audit Logging** | HAPI's built-in access logging — required for NATA and Australian Privacy Act compliance |
| **Database** | SQL Server — persistent, backed up, access-controlled |
| **Network** | FHIR server not internet-facing — internal network only |

---

## Running the Server

```bash
# 1. Start the server
cd prelab-fhir-server
docker compose up -d

# 2. Watch startup logs (~30–60s first time)
docker compose logs -f hapi-fhir

# 3. Verify the server is ready
./scripts/health-check.sh          # Mac/Linux/WSL
python scripts/health-check.py     # Windows

# 4. Load seed data
./scripts/seed.sh

# 5. Load AU profiles
./scripts/load-au-profiles.sh      # Mac/Linux/WSL
python scripts/load-au-profiles.py # Windows

# 6. Open HAPI browser UI
# http://localhost:8090
```

---

## Project Structure

```
prelab-fhir-server/
├── docker-compose.yml          # HAPI FHIR service definition
├── hapi-config/
│   └── application.yaml        # HAPI configuration (FHIR version, DB, CORS, Spring fixes)
├── seed/                       # Sample FHIR resources for dev/testing
├── scripts/
│   ├── seed.sh                 # POST seed resources to HAPI
│   ├── health-check.sh         # Verify server health (Mac/Linux)
│   ├── load-au-profiles.sh     # Load AU profile packages (Mac/Linux)
│   └── load-au-profiles.py     # Load AU profile packages (Windows)
├── .au-profiles-cache/         # Cached AU Core + AU eRequesting packages
│   ├── au-core/
│   └── au-ereq/
├── TECHNICAL-OVERVIEW.md       # This document
└── README.md                   # Quick-start instructions
```

---

*Last updated: March 2026*
