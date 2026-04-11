# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What This Is

PreLab FHIR Server — a custom-built FHIR R4 server (Java 21 / Spring Boot 3.4) for the PreLab pathology collection centre application. Uses Docker backed by SQL Server (`KestralFHIR` database, `prelab` schema). Configured for Australian FHIR profiles (AU Core 1.0.0, AU eRequesting 1.0.0).

The previous HAPI FHIR JPA Server files (`Dockerfile.hapi`, `hapi-config/`) are retained for reference and rollback.

## Common Commands

```bash
# Start the server (first run triggers image build)
docker compose up -d

# Rebuild after source or Dockerfile changes
docker compose build

# Watch startup logs (~10s start, ~30s first start with schema creation)
docker compose logs -f hapi-fhir

# Verify server health
python scripts/health-check.py     # Windows
./scripts/health-check.sh          # Mac/Linux/WSL

# Seed sample data
python scripts/seed.py             # Windows
./scripts/seed.sh                  # Mac/Linux/WSL

# Load AU profiles (cached in .au-profiles-cache/)
python scripts/load-au-profiles.py # Windows
./scripts/load-au-profiles.sh      # Mac/Linux/WSL

# Set up SQL Server database and user (first-time only)
python scripts/setup-sqlserver.py

# Run tests (requires SQL Server running locally)
cd server && ./gradlew test

# Capture golden files for HAPI baseline comparison
python scripts/capture-golden-files.py

# Stop
docker compose down
```

FHIR endpoint: `http://localhost:8090/fhir`

## Architecture

```
PLS Database (lab system)
  -> Mirth Connect (transforms to FHIR R4)
  -> PreLab FHIR Server (this repo, port 8090, SQL Server backend)
  -> PreLab React/TypeScript SPA
```

### Custom Server (`server/`)

Java 21 / Spring Boot 3.4 / Gradle (Kotlin DSL):

```
server/src/main/java/com/prelab/fhir/
  config/         ResourceRegistry (central type definitions), CORS, Jackson, schema init
  controller/     MetadataController, FhirResourceController (single controller for all 6 types), GlobalExceptionHandler
  model/          JPA entities: BaseResourceEntity + 6 resource types + ResourceIdentifier + ResourceCode + AuditLog
  repository/     Spring Data JPA repositories (one per entity)
  service/        AbstractResourceService (CRUD template), 6 concrete services, SearchService, AuditService, ResourceServiceRouter
  search/         SearchParameterParser, SearchQueryBuilder (parameterized SQL), BundleBuilder, IncludeResolver
  security/       SecurityHeadersFilter, RateLimitFilter
  util/           FhirIdGenerator, OperationOutcomeBuilder
```

**Key design decisions:**
- Denormalized storage: full FHIR JSON in `resource_json` (nvarchar max) + indexed search columns per resource type
- `resource_identifiers` table for token search (system + value); `resource_codes` table for code search
- Meta (versionId, lastUpdated) injected at write time — reads return `resource_json` with no parsing
- Search uses `JdbcTemplate` with parameterized SQL; CRUD uses Spring Data JPA
- `ResourceRegistry` is the single source of truth for supported types, search params, column mappings

**Supported resource types (6):** Patient, Practitioner, Organization, Location, ActivityDefinition, ServiceRequest

## Key Configuration

- **Server config:** `server/src/main/resources/application.yml` — reads `HAPI_DB_URL`, `HAPI_DB_USERNAME`, `HAPI_DB_PASSWORD` from environment
- **Database:** SQL Server on host machine, accessed via `host.docker.internal`. Uses `prelab` schema (coexists with HAPI tables)
- **SQL Server port:** Currently using dynamic port 62056 (TODO: change to static 1433)
- **Docker:** Multi-stage build with `eclipse-temurin:21-jdk-alpine` (build) and `eclipse-temurin:21-jre-alpine` (runtime)
- **HikariCP:** min idle 2, max pool 10
- **CORS:** All origins allowed (dev only)
- **Rate limiting:** 300 req/min/IP (in-memory counter)
- **Audit logging:** All writes logged to `prelab.audit_log` table

## Environment Variables

The `.env` file (not committed) must contain:
- `HAPI_DB_PASSWORD` (required — compose will error without it)
- `HAPI_DB_USERNAME` (defaults to `fhir_user`)

`HAPI_DB_URL` is set in `docker-compose.yml` directly (pointing to `host.docker.internal:62056`).

## Seed Data

Resources in `seed/` use `PUT` (upsert) or `POST` via the seed script, so re-running is safe. Only `organization.json` has an explicit `id` (uses PUT); the other 4 use POST with server-assigned IDs. Organization is posted first since Location references it.

Key Australian identifier systems:
- IHI: `http://ns.electronichealth.net.au/id/hi/ihi/1.0`
- Medicare: `http://ns.electronichealth.net.au/id/medicare-number`
- HPI-I: `http://ns.electronichealth.net.au/id/hi/hpii/1.0`
- HPI-O: `http://ns.electronichealth.net.au/id/hi/hpio/1.0`
- Medicare provider number: `http://ns.electronichealth.net.au/id/medicare-provider-number`

## HAPI Reference Files (Retained)

- `Dockerfile.hapi` — previous custom HAPI image with MSSQL JDBC driver
- `hapi-config/application.yaml` — heavily annotated with HAPI-specific vs business-requirement notes

## Important Notes

- SQL Server must have TCP/IP enabled and the `KestralFHIR` database + `fhir_user` login created (see `scripts/setup-sqlserver.sql`)
- The `prelab` schema is auto-created on first startup via `SchemaInitializer`
- Hibernate `ddl-auto: update` creates/updates tables — no manual schema management needed
- Data persists across container restarts (SQL Server backend)
- Integration tests require a `KestralFHIR_Test` database on the same SQL Server
