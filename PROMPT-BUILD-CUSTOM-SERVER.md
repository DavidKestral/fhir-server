# Prompt: Build Custom PreLab FHIR R4 Server

> **Give this entire file to Claude Code as the prompt. The skills files in `.claude/skills/` provide the detailed specifications — this prompt tells Claude what to do and in what order.**

---

## Objective

Replace the HAPI FHIR JPA Server in this repository with a custom-built FHIR R4 server. The custom server must be a drop-in replacement: both clients (PreLab React/TypeScript SPA and Mirth Connect) must work by changing only the endpoint URL. The existing SQL Server database (`KestralFHIR`) and Docker-based deployment must be preserved.

---

## Technology Stack

- **Language:** Java 21
- **Framework:** Spring Boot 3.x
- **HTTP:** Spring Web (embedded Tomcat)
- **Database access:** Spring Data JPA + Hibernate with SQL Server dialect
- **SQL Server driver:** `com.microsoft.sqlserver:mssql-jdbc` (already used in the current Dockerfile)
- **JSON:** Jackson (bundled with Spring Boot) — all FHIR serialisation/deserialisation
- **Build tool:** Gradle (Kotlin DSL) or Maven — choose one and be consistent
- **Testing:** JUnit 5 + Spring Boot Test + RestAssured
- **Docker:** Multi-stage Dockerfile producing a minimal JRE image

---

## Reference Specifications

Read these skills files carefully before writing any code. They are the single source of truth for what the server must do:

1. **`.claude/skills/fhir-server-scope.md`** — Resource types, interactions, search parameters, Australian identifiers, database connection, deployment model, what is NOT required.
2. **`.claude/skills/performance-optimization.md`** — Storage model (denormalised search columns + full JSON), indexing strategy, connection pooling, pagination, caching, latency targets.
3. **`.claude/skills/security-vulnerability-prevention.md`** — Input validation, SQL injection prevention (parameterised queries only), secrets management, CORS, HTTP security headers, audit logging, rate limiting, error handling.
4. **`.claude/skills/fhir-protocol-conformance.md`** — Exact HTTP request/response formats, search modifier behaviour (string prefix, :contains, :exact), token search parsing, Bundle structure, CapabilityStatement, OperationOutcome error format, ID rules, content negotiation.
5. **`.claude/skills/testing-validation-strategy.md`** — Integration test cases, golden-file tests, security tests, seed-data fixtures.

---

## Constraints

1. **Do NOT modify the seed data files** in `seed/`. The custom server must accept them as-is via PUT upsert.
2. **Do NOT modify the existing scripts** (`seed.py`, `health-check.py`, etc.) — they must work against the custom server at `http://localhost:8090/fhir` without changes.
3. **Use the same SQL Server database** (`KestralFHIR`) and credentials pattern (environment variables from `.env`). The custom server's tables must coexist with HAPI's existing tables during migration — use a separate schema (e.g., `prelab`) or a table prefix.
4. **Port mapping stays the same:** host 8090 → container 8080.
5. **Keep the current `docker-compose.yml` structure.** Replace the `hapi-fhir` service's build context with the custom server. Preserve the environment variable pattern (`HAPI_DB_URL`, `HAPI_DB_USERNAME`, `HAPI_DB_PASSWORD`) — rename them internally if desired, but accept the existing env var names for backward compatibility.
6. **No external services.** No Elasticsearch, Redis, RabbitMQ, or any other infrastructure dependency. Only SQL Server.
7. **All FHIR responses must be JSON.** XML support is not required.

---

## Implementation Order

Follow this order strictly. Complete and verify each phase before starting the next. Do not skip ahead.

### Phase 1: Project scaffolding

1. Create a new directory `server/` in the repository root for the custom server source code.
2. Initialise a Spring Boot 3.x project with:
   - Java 21
   - Dependencies: `spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `mssql-jdbc`, `jackson-databind`, `spring-boot-starter-test`, `spring-boot-starter-validation`
   - Application properties that read `HAPI_DB_URL`, `HAPI_DB_USERNAME`, `HAPI_DB_PASSWORD` from environment variables.
   - Hibernate configured for SQL Server dialect with `ddl-auto: update`.
3. Create a `Dockerfile` in `server/` that builds the application and produces a minimal runtime image.
4. Update `docker-compose.yml` to build from `server/` instead of `Dockerfile.hapi`. Keep the same service name, ports, environment variables, and network.
5. **Verify:** `docker compose build` succeeds and the container starts (even if no endpoints work yet).

### Phase 2: Database schema and entity model

1. Define JPA entities for each of the 6 resource types following the storage model in `performance-optimization.md`:
   - Surrogate `id` (auto-increment), `fhir_id` (unique), `version_id`, `last_updated`, denormalised search columns, `resource_json` (full FHIR JSON as `nvarchar(max)`).
   - Use a `prelab` schema (`@Table(schema = "prelab")`).
2. Define a `resource_identifiers` table for token-based identifier search (system + value, FK to each resource table).
3. Define an `audit_log` table (append-only) per the security skill.
4. **Verify:** Start the server, confirm Hibernate creates all tables in SQL Server. Check with `SELECT * FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'prelab'`.

### Phase 3: CapabilityStatement (GET /fhir/metadata)

1. Implement `GET /fhir/metadata` returning a hardcoded (cached) `CapabilityStatement` per `fhir-protocol-conformance.md` §11.
2. List all 6 resource types with their supported interactions and search parameters.
3. **Verify:** `python scripts/health-check.py` passes. `curl http://localhost:8090/fhir/metadata` returns valid JSON with `fhirVersion: "4.0.1"`.

### Phase 4: Create and Read

1. Implement `POST /fhir/{Type}` (create) for all 6 resource types:
   - Parse JSON, validate `resourceType` matches URL, assign server-generated `id`, set `meta.versionId` = 1 and `meta.lastUpdated`, extract search columns, store in database.
   - Return `201 Created` with `Location` header.
2. Implement `PUT /fhir/{Type}/{id}` (update/upsert):
   - If resource exists: update JSON, increment `versionId`, update search columns. Return `200 OK`.
   - If resource does not exist: create with client-supplied `id`. Return `201 Created`.
   - Validate `id` in body matches URL.
3. Implement `GET /fhir/{Type}/{id}` (read):
   - Fetch by `fhir_id`, return `resource_json` with injected `meta` fields.
   - Return `404` with `OperationOutcome` if not found.
   - Return `410 Gone` for soft-deleted resources.
   - Set `ETag` and `Last-Modified` headers.
4. Implement `DELETE /fhir/{Type}/{id}` (soft delete):
   - Set `deleted` flag, return `200` with `OperationOutcome`.
5. **Verify:** Run `python scripts/seed.py` — all 5 seed resources should load successfully (all `OK`). Then `GET` each seeded resource by ID and confirm the response matches the seed JSON (plus server-added `meta` fields).

### Phase 5: Search

1. Implement `GET /fhir/{Type}?params` for all 6 resource types.
2. Implement search parameter parsing per `fhir-protocol-conformance.md` §7:
   - String search: case-insensitive prefix match (default), `:contains` (substring), `:exact` (case-sensitive full match).
   - Token search: `system|value`, `|value`, `value` parsing.
   - Date search: precision-based matching with `eq`, `ne`, `gt`, `lt`, `ge`, `le` prefixes.
   - Reference search: extract type/id from relative or absolute references.
3. Implement `_count` (default 20, max 200), `_offset`, `_sort` (with `-` prefix for descending).
4. Build search result Bundles per `fhir-protocol-conformance.md` §6: `type: searchset`, correct `total`, pagination `link` entries, `entry[].search.mode`.
5. Reject unknown search parameters with `400` and `OperationOutcome`.
6. **Verify:** Run every search test case from `testing-validation-strategy.md` §2 (S-01 through S-16). All must pass.

### Phase 6: _include and _revinclude

1. Implement `_include` per `fhir-protocol-conformance.md` §8.
2. Implement `_revinclude` per §9.
3. **Verify:** `GET /fhir/Location?status=active&_include=Location:organization` returns both the Location and the linked Organization (with correct `search.mode` values).

### Phase 7: Cross-cutting concerns

1. **CORS:** Add a filter/interceptor that sets CORS headers per the security skill. Allow all origins in dev.
2. **HTTP security headers:** `X-Content-Type-Options`, `X-Frame-Options`, `Content-Security-Policy` per the security skill §6.
3. **Input validation:** Max payload size (1 MB), max JSON depth (50), Content-Type enforcement, ID format validation.
4. **Rate limiting:** Per-IP request limits using an in-memory counter (no Redis). Use a servlet filter or Spring interceptor.
5. **Audit logging:** Write to the `audit_log` table on every create, update, and delete. Include fields from the security skill §8.
6. **Structured logging:** Configure Logback to output JSON log lines with request method, path, status, duration.
7. **Error handling:** Global exception handler that converts all errors to `OperationOutcome` responses. Never expose stack traces.
8. **Verify:** Send malformed requests and confirm proper error responses. Check `audit_log` table has entries after write operations.

### Phase 8: Integration tests

1. Write JUnit 5 integration tests covering all test cases from `testing-validation-strategy.md` §2 (R-01 through E-04).
2. Use Spring Boot's `@SpringBootTest` with `WebEnvironment.RANDOM_PORT` and RestAssured.
3. Use a test SQL Server database (`KestralFHIR_Test`) or H2 in-memory for tests — configure via test profile.
4. Seed the test database with the resources from `seed/` in a `@BeforeAll` method.
5. **Verify:** `./gradlew test` (or `mvn test`) passes with all tests green.

### Phase 9: Golden-file capture and comparison

1. Create a script (`scripts/capture-golden-files.py`) that:
   - Sends the requests listed in `testing-validation-strategy.md` §3 to a running server.
   - Normalises responses (strip `meta.lastUpdated`, `meta.versionId`, `Bundle.link` URLs, sort entries).
   - Saves to `test/golden/`.
2. Run this script against the running HAPI server first to capture baselines.
3. Run against the custom server and diff. Fix any discrepancies.
4. **Verify:** Zero differences between HAPI and custom server golden files (after normalisation).

### Phase 10: Documentation update

1. Update `CLAUDE.md` to reflect the new server (build commands, project structure, how to run tests).
2. Update `TECHNICAL-OVERVIEW.md` technology stack section.
3. Update `README.md` with new getting-started instructions.
4. Keep all existing HAPI files (`Dockerfile.hapi`, `hapi-config/`) in the repo with a note that they are retained for reference and rollback.

---

## Quality Gates

Do not consider a phase complete unless:

- The verification step passes.
- There are no compile errors or warnings.
- All existing scripts (`seed.py`, `health-check.py`) work without modification.
- The code follows the rules in all 5 skills files.

If a phase's verification fails, fix the issue before moving to the next phase. Do not accumulate technical debt across phases.

---

## What NOT to Build

Refer to the "What Is Explicitly NOT Required" section in `fhir-server-scope.md`. In particular:

- No XML support
- No subscriptions
- No partitioning / multi-tenancy
- No Elasticsearch / Lucene
- No Batch / Transaction Bundles
- No GraphQL
- No SMART on FHIR / OAuth2 (deferred)
- No $export (deferred)
- No Narrative generation
- No profile validation at write time
