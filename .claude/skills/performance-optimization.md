# Skill: Performance & Code Optimization

## Purpose

This skill guides Claude when writing, reviewing, or refactoring code for the custom PreLab FHIR server. Every recommendation targets the specific resource types, search patterns, and data volumes described in `fhir-server-scope.md`.

---

## Technology Constraints

These constraints are fixed by the project architecture and should not be second-guessed:

- **Database:** Microsoft SQL Server (existing KestralFHIR instance)
- **Deployment:** Docker container, stateless, single instance (not horizontally scaled)
- **Clients:** PreLab React SPA (reads), Mirth Connect (writes) — both JSON-only
- **Data volume:** Single pathology collection organisation; thousands of patients, not millions

---

## Database Access

### Connection pooling

- Use a connection pool (e.g. HikariCP for Java, `sqlalchemy` pool for Python, `tedious` pool for Node.js). Never open a new connection per request.
- **Min pool size:** 2 (low idle cost, fast warm-up)
- **Max pool size:** 10 (single-instance server with modest concurrency)
- **Connection timeout:** 5 seconds — fail fast if SQL Server is unreachable
- **Idle timeout:** 300 seconds — recycle connections before SQL Server's own timeout

### Query patterns

- **Parameterised queries only.** Never interpolate user input into SQL strings. This is both a performance benefit (query plan reuse) and a security requirement.
- Use `nvarchar` for all string columns storing FHIR data (Australian names contain diacritics and Unicode).
- Store the full FHIR JSON resource as a single `nvarchar(max)` column alongside indexed columns. This avoids expensive JSON reconstruction on read.
- For `read` operations (`GET /fhir/{Type}/{id}`), select by primary key only — this must be a single-row index seek, never a scan.

### Indexing strategy

Design indexes around the search parameters in `fhir-server-scope.md`. Each resource table should have:

| Index Type | Columns | Purpose |
|---|---|---|
| Clustered PK | `resource_id` (internal surrogate) | Fast read by ID |
| Unique | `fhir_id` (the logical FHIR id) | Enforce uniqueness, fast lookup |
| Non-clustered | `identifier_system`, `identifier_value` | Token search on Australian identifiers (IHI, Medicare, HPI-I, etc.) |
| Non-clustered | `family_name` | String search with prefix matching (`LIKE 'Smith%'`) |
| Non-clustered | `given_name` | String search with prefix matching |
| Non-clustered | `status` | Token search (Location, ActivityDefinition, ServiceRequest) |

**`:contains` modifier warning:** The `:contains` search (`Patient?family:contains=smi`) translates to `LIKE '%smi%'` which cannot use a B-tree index. Acceptable approaches in priority order:

1. **Accept the table scan** — the dataset is small (thousands of patients). A scan on a narrow column is fast enough. This is the recommended starting point.
2. **SQL Server Full-Text Index** — add a full-text index on `family_name` / `given_name` if scans become measurably slow. Use `CONTAINS()` or `FREETEXT()` instead of `LIKE`.
3. **Trigram index** — not natively supported in SQL Server; skip unless switching to PostgreSQL.

Do not prematurely optimise for `:contains`. Measure first.

### Identifier search

Identifiers use a composite token format: `system|value`. Store them in a separate `resource_identifiers` table:

```
resource_identifiers
  resource_type   varchar(40)
  resource_id     int (FK)
  system          nvarchar(255)
  value           nvarchar(255)
  INDEX ix_identifier (system, value)  -- covers the token search
```

This avoids JSON parsing at query time and supports the `identifier=system|value` search pattern used by both PreLab and Mirth Connect.

---

## Resource Storage Model

### Recommended table layout per resource type

```
patients
  id              int IDENTITY (surrogate PK, clustered)
  fhir_id         varchar(64) UNIQUE NOT NULL
  version_id      int NOT NULL DEFAULT 1
  last_updated    datetime2 NOT NULL DEFAULT SYSUTCDATETIME()
  family_name     nvarchar(255)       -- denormalised for search
  given_name      nvarchar(255)       -- denormalised for search
  birth_date      date                -- denormalised for search
  gender          varchar(20)         -- denormalised for search
  resource_json   nvarchar(max)       -- the complete FHIR resource
```

**Why denormalise search columns?** Extracting values from `nvarchar(max)` JSON at query time (`JSON_VALUE()`) is orders of magnitude slower than reading a narrow indexed column. Pre-extract searchable fields at write time.

**Why keep the full JSON?** Reconstructing a FHIR resource from normalised tables is complex and error-prone. The full JSON is the source of truth. Denormalised columns are write-time projections used only for search.

### Write path

On `PUT` or `POST`:
1. Parse the incoming JSON
2. Extract searchable fields into denormalised columns
3. Store the full JSON in `resource_json`
4. Upsert into the `resource_identifiers` table
5. Return the stored resource with server-assigned `meta.versionId` and `meta.lastUpdated`

### Read path

On `GET /fhir/{Type}/{id}`:
1. Select `resource_json` by `fhir_id` (index seek)
2. Inject current `meta.versionId` and `meta.lastUpdated` into the JSON
3. Return — no JSON reconstruction needed

---

## Pagination

- **Default page size:** 20 (matches PreLab frontend)
- **Maximum page size:** 200 (prevents accidental full dumps)
- Use **offset-based pagination** (`_count` + `_offset` parameters) for simplicity. Keyset/cursor pagination is not needed at current scale.
- Always include `Bundle.total` — run a `COUNT(*)` in the same query or as a parallel query. For small tables this is negligible; if it becomes expensive, cache the count for 60 seconds.
- Generate `next` / `previous` links in the Bundle only when there are more pages.

---

## Response Serialisation

- Serialise JSON once and stream it to the HTTP response. Do not build an in-memory string of the entire Bundle before sending.
- For single-resource reads, the stored `resource_json` is already valid JSON — write it directly to the response body with minimal transformation (inject `meta` fields).
- **Pretty-print** adds ~30% to payload size. Default to pretty in dev, compact in production. Support the `_pretty=true` parameter.

---

## Caching

### HTTP caching

- Set `ETag` (based on `version_id`) and `Last-Modified` headers on all resource reads.
- Support `If-None-Match` / `If-Modified-Since` to return 304 Not Modified. This eliminates redundant JSON serialisation for unchanged resources.

### Server-side caching

- **CapabilityStatement:** Cache in memory — it changes only on server restart.
- **Search results:** Do not cache search result sets. The dataset is small enough that re-querying SQL Server is fast, and caching search results introduces stale-data complexity.
- **Individual resources:** Optional. An LRU cache of frequently-read resources (by `fhir_id`) can avoid SQL round-trips. Invalidate on write. Start without this and add only if read latency is a measured problem.

---

## Startup & Health

- **Startup:** Pre-warm the connection pool by executing a lightweight query (`SELECT 1`) on each connection at startup.
- **Health check:** `GET /fhir/metadata` must return HTTP 200 with the CapabilityStatement. This is used by Docker health checks and the existing `health-check.py` script. It should not hit the database — serve from cache.
- **Readiness:** If the server cannot reach SQL Server, return HTTP 503 on all endpoints (not just metadata).

---

## Logging & Observability

- Log every request with: HTTP method, path, status code, response time (ms), resource type, resource count (for searches).
- Use structured logging (JSON log lines) for parseability.
- Log slow queries (>500ms) at WARN level.
- Do not log request/response bodies by default (PHI risk). Provide a debug flag to enable body logging in dev.

---

## What NOT to Optimise

These are common over-engineering traps for a server at this scale:

- **Do not add an in-memory search engine** (Elasticsearch, Lucene). SQL Server indexes are sufficient for the search patterns and data volume.
- **Do not implement GraphQL.** Neither client uses it.
- **Do not shard or partition tables.** Single-organisation, single-database, single-partition.
- **Do not implement write-ahead logs or event sourcing.** Simple CRUD with version numbering is sufficient.
- **Do not add Redis/Memcached.** SQL Server with a connection pool handles the concurrency. Add caching only if measured latency is unacceptable.
- **Do not pre-compute search result counts asynchronously.** `COUNT(*)` on small tables is fast.

---

## Performance Benchmarks (Targets)

These are reasonable targets for the expected data volume and single-instance deployment:

| Operation | Target Latency (p95) | Notes |
|---|---|---|
| `GET /fhir/{Type}/{id}` | < 10ms | Index seek + JSON return |
| `GET /fhir/Patient?family:contains=smi` | < 50ms | Table scan on narrow column, small table |
| `GET /fhir/Patient?identifier=system\|value` | < 10ms | Index seek on identifier table |
| `PUT /fhir/{Type}/{id}` | < 30ms | Parse + extract + upsert |
| `GET /fhir/metadata` | < 1ms | Cached in memory |
| Search with `_include` | < 100ms | Additional query per included type |
