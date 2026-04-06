# PreLab FHIR Server

A HAPI FHIR R4 server for the PreLab pathology collection centre application, using HAPI's embedded H2 database for development and configured for Australian FHIR profiles (AU Core, AU eRequesting).

---

## Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│  PLS Database                                                   │
│  (Laboratory Information System)                                │
│  • DB triggers fire on new/updated records                      │
└──────────────────────┬──────────────────────────────────────────┘
                       │ DB trigger events
                       ▼
┌─────────────────────────────────────────────────────────────────┐
│  Mirth Connect                                                  │
│  Integration Engine                                             │
│  • Polls / receives PLS DB trigger events                       │
│  • Transforms PLS data → FHIR R4 resources                     │
│  • POSTs resources to HAPI FHIR (Patient, ServiceRequest, etc.) │
└──────────────────────┬──────────────────────────────────────────┘
                       │ FHIR R4 REST (PUT/POST)
                       ▼
┌─────────────────────────────────────────────────────────────────┐
│  HAPI FHIR JPA Server (hapiproject/hapi:latest)                │
│  Port 8090 — R4, JSON, CORS enabled                            │
│  AU Core + AU eRequesting StructureDefinitions loaded          │
│                        │                                        │
│              Embedded H2 (dev) / SQL Server (prod)             │
└──────────────────────┬──────────────────────────────────────────┘
                       │ FHIR R4 REST (GET / search)
                       ▼
┌─────────────────────────────────────────────────────────────────┐
│  PreLab (React/TypeScript SPA)                                  │
│  • Patient search                                               │
│  • Practitioner lookup                                          │
│  • Collection centre (Location) search                          │
│  • Lab test (ActivityDefinition) catalogue                      │
└─────────────────────────────────────────────────────────────────┘
```

---

## Prerequisites

- [Docker Desktop](https://www.docker.com/products/docker-desktop/) (or Docker Engine + Compose v2)
- `curl` and `python` — used by the helper scripts
- Bash shell (Git Bash on Windows is fine)

> **Note:** Allocate at least 2 GB of RAM to Docker Desktop (Settings → Resources → Memory). HAPI FHIR may fail to start with insufficient memory.

---

## Setup

### 1. Start the stack

```bash
cd prelab-fhir-server
docker compose up -d
```

No external database setup needed — HAPI uses its embedded H2 database automatically. The first start takes ~30–60 s while HAPI initialises the schema. Watch logs with:

```bash
docker compose logs -f hapi-fhir
```

> **Note:** H2 data lives inside the container and is lost on restart. Re-seed after each restart with `./scripts/seed.sh`. This is acceptable for dev/prototyping; see [Switching to SQL Server](#switching-to-sql-server) when you need persistence.

### 2. Verify the server is ready

```bash
./scripts/health-check.sh
```

Expected output:
```
OK    Server is up
      Software     : HAPI FHIR Server ...
      FHIR version : 4.0.1
PASS  FHIR R4 (4.0.1) confirmed
```

### 3. Seed sample data

```bash
./scripts/seed.sh
```

Posts all resources in `seed/` and reports HTTP status for each.

### 4. Load AU profiles (optional but recommended)

Downloads and uploads AU Core 1.0.0 and AU eRequesting 1.0.0 StructureDefinitions so that profile validation works:

```bash
./scripts/load-au-profiles.sh
```

Downloads are cached in `.au-profiles-cache/` — safe to re-run.

### 5. Open the HAPI web UI

Visit [http://localhost:8090](http://localhost:8090) for the HAPI FHIR browser.

---

## Stopping / resetting

```bash
# Stop containers (H2 data is lost — re-seed on next start)
docker compose down

# Remove the container entirely
docker compose down --remove-orphans
```

---

## Switching to SQL Server

When moving to a persistent database, add the following to `hapi-config/application.yaml` and restart:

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

**Important:** The Microsoft JDBC driver (`mssql-jdbc-*.jar`) is not bundled in the `hapiproject/hapi` image. Options:

1. **Custom Docker image** — extend `hapiproject/hapi` and `COPY` the jar into `/app/libs/`.
2. **Volume mount** — mount the jar and set `LOADER_PATH=/extra-libs` in the container environment so Spring Boot's launcher picks it up.

Once connected to SQL Server, HAPI will auto-create its schema on first start.

---

## Key FHIR Search Examples

All requests below target `http://localhost:8090/fhir`.

### Patient

```bash
# Search by family name (exact)
curl "http://localhost:8090/fhir/Patient?family=Smith" -H "Accept: application/fhir+json" | jq .

# Search by family name (partial, requires allow_contains_searches=true)
curl "http://localhost:8090/fhir/Patient?family:contains=smi" -H "Accept: application/fhir+json" | jq .

# Search by Medicare number
curl "http://localhost:8090/fhir/Patient?identifier=http://ns.electronichealth.net.au/id/medicare-number|2428778132" \
  -H "Accept: application/fhir+json" | jq .

# Search by IHI
curl "http://localhost:8090/fhir/Patient?identifier=http://ns.electronichealth.net.au/id/hi/ihi/1.0|8003608166690503" \
  -H "Accept: application/fhir+json" | jq .

# Search by birthdate + name
curl "http://localhost:8090/fhir/Patient?birthdate=1985-04-12&family=Smith" \
  -H "Accept: application/fhir+json" | jq .
```

### Practitioner

```bash
# Search by provider number
curl "http://localhost:8090/fhir/Practitioner?identifier=http://ns.electronichealth.net.au/id/medicare-provider-number|2426621B" \
  -H "Accept: application/fhir+json" | jq .

# Search by name
curl "http://localhost:8090/fhir/Practitioner?name=Johnson" \
  -H "Accept: application/fhir+json" | jq .
```

### Location (collection centre)

```bash
# All outpatient labs
curl "http://localhost:8090/fhir/Location?type=http://terminology.hl7.org/CodeSystem/v3-RoleCode|LABOE" \
  -H "Accept: application/fhir+json" | jq .

# By name (partial)
curl "http://localhost:8090/fhir/Location?name:contains=Sydney" \
  -H "Accept: application/fhir+json" | jq .

# Near a coordinate (requires _near search parameter)
curl "http://localhost:8090/fhir/Location?near=-33.8688|151.2055|5|km" \
  -H "Accept: application/fhir+json" | jq .
```

### Lab test catalogue (ActivityDefinition)

```bash
# Search by SNOMED code
curl "http://localhost:8090/fhir/ActivityDefinition?code=http://snomed.info/sct|26604007" \
  -H "Accept: application/fhir+json" | jq .

# Search by LOINC code
curl "http://localhost:8090/fhir/ActivityDefinition?code=http://loinc.org|58410-2" \
  -H "Accept: application/fhir+json" | jq .

# Search by title (partial)
curl "http://localhost:8090/fhir/ActivityDefinition?title:contains=blood" \
  -H "Accept: application/fhir+json" | jq .
```

### Organization

```bash
# By HPI-O
curl "http://localhost:8090/fhir/Organization?identifier=http://ns.electronichealth.net.au/id/hi/hpio/1.0|8003627500000310" \
  -H "Accept: application/fhir+json" | jq .
```

---

## Configuration

| Setting | Value | Notes |
|---|---|---|
| FHIR version | R4 (4.0.1) | |
| Database | H2 (embedded) | In-memory for dev; lost on restart |
| Default page size | 20 | Max 200 |
| Contains search | Enabled | Fuzzy/partial text search |
| CORS | All origins | Restrict in production |
| Bulk export | Enabled | `$export` operation |
| Multiple delete | Enabled | Dev convenience |

---

## AU Profile Conformance

### AU Core 1.0.0
Canonical base: `http://hl7.org.au/fhir/core`

Key profiles used:
- Patient: `http://hl7.org.au/fhir/core/StructureDefinition/au-core-patient`
- Practitioner: `http://hl7.org.au/fhir/core/StructureDefinition/au-core-practitioner`
- Organization: `http://hl7.org.au/fhir/core/StructureDefinition/au-core-organization`
- Location: `http://hl7.org.au/fhir/core/StructureDefinition/au-core-location`

### AU eRequesting 1.0.0
Canonical base: `http://hl7.org.au/fhir/ereq`
Publication: `https://hl7.org.au/fhir/ereq/1.0.0/`

Key profiles used:
- ActivityDefinition: `http://hl7.org.au/fhir/ereq/StructureDefinition/au-erequesting-patholabtest`
- ServiceRequest: `http://hl7.org.au/fhir/ereq/StructureDefinition/au-erequesting-servicerequest-path`

### Australian identifiers

| Identifier | System |
|---|---|
| IHI | `http://ns.electronichealth.net.au/id/hi/ihi/1.0` |
| Medicare number | `http://ns.electronichealth.net.au/id/medicare-number` |
| HPI-I | `http://ns.electronichealth.net.au/id/hi/hpii/1.0` |
| HPI-O | `http://ns.electronichealth.net.au/id/hi/hpio/1.0` |
| Medicare provider number | `http://ns.electronichealth.net.au/id/medicare-provider-number` |
| ABN | `http://hl7.org.au/id/abn` |

### Notes

- HAPI does **not** enforce profile conformance by default. Run `./scripts/load-au-profiles.sh` and set `validate_requests_enabled: true` in `hapi-config/application.yaml` to enable server-side validation (significant performance impact — keep off in dev).
- AU Base 5.x is a dependency of AU Core 1.0.0; `load-au-profiles.sh` loads AU Core and AU eRequesting packages which bundle their AU Base dependencies.

---

## Project structure

```
prelab-fhir-server/
├── docker-compose.yml          # HAPI FHIR service (H2 embedded, no external DB)
├── hapi-config/
│   └── application.yaml        # HAPI configuration overrides
├── seed/
│   ├── patient.json            # AU Core Patient (IHI + Medicare)
│   ├── practitioner.json       # AU Core Practitioner (HPI-I + provider number)
│   ├── organization.json       # AU Core Organization (PreLab)
│   ├── location.json           # AU Core Location (collection centre)
│   └── activity-definition-fbc.json  # AU eRequesting lab test (FBC)
├── scripts/
│   ├── seed.sh                 # POST seed resources to HAPI
│   ├── health-check.sh         # Verify server + FHIR version
│   └── load-au-profiles.sh     # Download + upload AU profile packages
└── README.md
```
