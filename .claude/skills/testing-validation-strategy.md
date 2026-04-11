# Skill: Testing & Validation Strategy

## Purpose

This skill defines how to verify that the custom PreLab FHIR server is behaviourally identical to the HAPI server it replaces. Every test targets the specific interactions, search parameters, and resource types described in `fhir-server-scope.md` and the protocol behaviours in `fhir-protocol-conformance.md`.

The overarching goal: **both clients (PreLab frontend and Mirth Connect) must work identically when pointed at the custom server without any client-side changes.**

---

## Test Categories

| Category | What It Validates | When to Run |
|---|---|---|
| Unit tests | Individual functions (JSON parsing, search param extraction, SQL generation) | Every commit |
| Integration tests | Full HTTP request → database → HTTP response cycle | Every commit |
| Conformance tests | FHIR protocol correctness against the spec | Every PR |
| Golden-file tests | Exact response matching against HAPI baseline | During migration |
| Side-by-side tests | Live traffic replay to both servers, diff responses | Pre-cutover |

---

## 1. Unit Tests

### What to unit test

- **Search parameter parsing:** Verify that `family:contains=smi` is parsed into `{param: "family", modifier: "contains", value: "smi"}`.
- **Token parameter parsing:** Verify that `identifier=http://ns.electronichealth.net.au/id/hi/ihi/1.0|8003608166690503` splits into `{system: "http://...ihi/1.0", value: "8003608166690503"}`.
- **Date parameter parsing:** Verify that `birthdate=ge1985-04-12` parses into `{prefix: "ge", value: "1985-04-12"}`.
- **ID validation:** Verify that `[A-Za-z0-9\-\.]{1,64}` is enforced. Reject `../../etc/passwd`, `DROP TABLE`, empty strings, strings > 64 chars.
- **Search field extraction:** Given a Patient JSON, verify that `family_name`, `given_name`, `birth_date`, `gender` are correctly extracted for denormalised storage.
- **Identifier extraction:** Given a Patient JSON with multiple identifiers, verify all `(system, value)` pairs are extracted for the identifier table.
- **Bundle construction:** Given a list of resources, page size, offset, and total count, verify the Bundle JSON has correct `total`, `link` entries, and `entry[].search.mode`.
- **OperationOutcome construction:** Verify error responses produce valid FHIR OperationOutcome JSON with correct severity and code.

### What NOT to unit test

- HTTP routing (covered by integration tests)
- Database queries (covered by integration tests with a real database)
- CORS headers (covered by integration tests)

---

## 2. Integration Tests

Integration tests send real HTTP requests to the running server and assert on HTTP status, headers, and response body. Use a test database (can be the same SQL Server instance with a separate test database).

### Setup

1. Start the custom server against a clean test database.
2. Seed the test database with the resources from `seed/` using the same `PUT` upsert pattern the seed script uses.
3. Run all test cases.
4. Tear down the test database.

### Test cases — Read

| Test ID | Request | Expected Status | Assertions |
|---|---|---|---|
| R-01 | `GET /fhir/Patient/{seeded-id}` | 200 | Body contains correct `resourceType`, `id`, `meta.versionId`, `meta.lastUpdated` |
| R-02 | `GET /fhir/Patient/nonexistent` | 404 | Body is `OperationOutcome` with `issue[0].code = "not-found"` |
| R-03 | `GET /fhir/Observation/123` | 404 | Unsupported resource type returns 404 |
| R-04 | `GET /fhir/Patient/{id}` with `Accept: application/xml` | 406 | Not Acceptable |
| R-05 | `GET /fhir/Patient/{id}` | 200 | `ETag` header present, matches `W/"{versionId}"` |
| R-06 | `GET /fhir/Patient/{id}` | 200 | `Content-Type: application/fhir+json; charset=utf-8` |

### Test cases — Create

| Test ID | Request | Expected Status | Assertions |
|---|---|---|---|
| C-01 | `POST /fhir/Patient` with valid body | 201 | `Location` header present, body has server-assigned `id` |
| C-02 | `POST /fhir/Patient` with invalid JSON | 400 | `OperationOutcome` with `code = "invalid"` |
| C-03 | `POST /fhir/Patient` with `Content-Type: text/plain` | 415 | Unsupported Media Type |
| C-04 | `POST /fhir/Patient` with `resourceType: "Practitioner"` | 400 | Type mismatch |
| C-05 | `POST /fhir/Patient` then `GET` the returned `id` | 200 | Round-trip: created resource is retrievable |

### Test cases — Update (Upsert)

| Test ID | Request | Expected Status | Assertions |
|---|---|---|---|
| U-01 | `PUT /fhir/Patient/{existing}` with updated name | 200 | `versionId` incremented, body reflects update |
| U-02 | `PUT /fhir/Organization/new-org` (new id) | 201 | Upsert creates new resource |
| U-03 | `PUT /fhir/Patient/123` with `id: "456"` in body | 400 | ID mismatch rejected |
| U-04 | `PUT /fhir/Patient/{id}` then `GET` | 200 | Updated resource is returned |
| U-05 | `PUT /fhir/Patient/{id}` twice with same body | 200 | Idempotent (no error, versionId may increment) |

### Test cases — Delete

| Test ID | Request | Expected Status | Assertions |
|---|---|---|---|
| D-01 | `DELETE /fhir/Patient/{existing}` | 200 or 204 | |
| D-02 | `GET /fhir/Patient/{deleted}` | 410 | Gone |
| D-03 | `DELETE /fhir/Patient/nonexistent` | 200 or 204 | Idempotent |
| D-04 | Search for deleted resource | 200 | Not included in search results |

### Test cases — Search

| Test ID | Request | Expected Status | Key Assertions |
|---|---|---|---|
| S-01 | `GET /fhir/Patient?family=Smith` | 200 | Bundle with matching patient(s), `total` correct |
| S-02 | `GET /fhir/Patient?family:contains=smi` | 200 | Matches "Smith" (substring) |
| S-03 | `GET /fhir/Patient?family:contains=xyz` | 200 | Empty Bundle with `total: 0` — NOT 404 |
| S-04 | `GET /fhir/Patient?identifier=http://ns.electronichealth.net.au/id/hi/ihi/1.0\|8003608166690503` | 200 | Matches seeded patient by IHI |
| S-05 | `GET /fhir/Patient?identifier=8003608166690503` | 200 | Matches by value only (any system) |
| S-06 | `GET /fhir/Patient?gender=female` | 200 | Token search on gender |
| S-07 | `GET /fhir/Patient?birthdate=1985-04-12` | 200 | Date search |
| S-08 | `GET /fhir/Patient?_count=1` | 200 | Bundle has exactly 1 entry, `next` link present if total > 1 |
| S-09 | `GET /fhir/Patient?_count=1&_offset=1` | 200 | Second page, `previous` link present |
| S-10 | `GET /fhir/Patient?foo=bar` | 400 | Unknown search parameter rejected |
| S-11 | `GET /fhir/Location?organization=Organization/prelab-org` | 200 | Reference search works |
| S-12 | `GET /fhir/Location?status=active&_include=Location:organization` | 200 | Bundle includes Location (mode=match) and Organization (mode=include) |
| S-13 | `GET /fhir/Patient?_sort=family` | 200 | Results sorted alphabetically by family name |
| S-14 | `GET /fhir/Patient?_sort=-family` | 200 | Results in reverse alphabetical order |
| S-15 | `GET /fhir/ActivityDefinition?code=http://snomed.info/sct\|26604007` | 200 | Matches FBC by SNOMED code |
| S-16 | `GET /fhir/Practitioner?identifier=http://ns.electronichealth.net.au/id/medicare-provider-number\|2426621B` | 200 | Matches seeded practitioner |

### Test cases — Metadata

| Test ID | Request | Expected Status | Assertions |
|---|---|---|---|
| M-01 | `GET /fhir/metadata` | 200 | Valid CapabilityStatement with `fhirVersion: "4.0.1"` |
| M-02 | `GET /fhir/metadata` | 200 | Lists all 6 resource types |
| M-03 | `GET /fhir/metadata` | 200 | Each resource type lists its supported search parameters |

### Test cases — CORS

| Test ID | Request | Expected Status | Assertions |
|---|---|---|---|
| X-01 | `OPTIONS /fhir/Patient` with `Origin: http://localhost:3000` | 200 | `Access-Control-Allow-Origin` present |
| X-02 | `GET /fhir/Patient` with `Origin: http://localhost:3000` | 200 | `Access-Control-Allow-Origin` in response |

### Test cases — Error handling

| Test ID | Request | Expected Status | Assertions |
|---|---|---|---|
| E-01 | `GET /fhir/` (no resource type) | 404 or 400 | OperationOutcome, not HTML |
| E-02 | `PATCH /fhir/Patient/123` | 405 | Method Not Allowed |
| E-03 | `POST /fhir/Patient` with 2 MB body | 413 | Payload Too Large |
| E-04 | `PUT /fhir/Patient/../../etc/passwd` | 400 | ID validation rejects path traversal |

---

## 3. Golden-File Tests (HAPI Baseline)

Capture the exact responses from the running HAPI server and use them as baselines for the custom server.

### Capture process

1. Start HAPI, seed data, and load AU profiles.
2. Run a suite of requests (all the search/read/metadata requests from §2 above).
3. Save each response body as a `.json` file in a `test/golden/` directory.
4. Normalise before saving:
   - Remove `meta.lastUpdated` (timestamps differ between servers).
   - Remove `meta.versionId` (version numbering may differ).
   - Remove `Bundle.link[].url` (base URL may differ).
   - Sort `Bundle.entry` by `fullUrl` (order may differ).

### Comparison process

1. Run the same requests against the custom server.
2. Apply the same normalisation.
3. Diff the responses.
4. Any structural difference (missing fields, different values, wrong resource count) is a failure.

### Golden files to capture

```
test/golden/
  patient-read.json                    # GET /fhir/Patient/{seeded-id}
  patient-search-family.json           # GET /fhir/Patient?family=Smith
  patient-search-contains.json         # GET /fhir/Patient?family:contains=smi
  patient-search-identifier-ihi.json   # GET /fhir/Patient?identifier=...ihi...
  patient-search-identifier-medicare.json
  practitioner-read.json
  practitioner-search-identifier.json
  organization-read.json
  location-read.json
  location-search-include.json         # with _include=Location:organization
  activity-definition-read.json        # verify contained resources preserved
  metadata.json                        # CapabilityStatement
```

---

## 4. Side-by-Side Tests (Pre-Cutover)

Before switching clients to the custom server, run both servers simultaneously and compare responses to live traffic.

### Architecture

```
                      ┌─── HAPI (port 8090) ───── Response A
PreLab / Mirth ──→ Proxy ─┤
                      └─── Custom (port 8091) ── Response B
                                                      ↓
                                              Diff A vs B → Log
```

### Implementation

1. A lightweight proxy (or test script) sends every incoming request to both servers.
2. Response bodies are normalised (same rules as golden-file tests).
3. Differences are logged with: timestamp, request URL, field path, HAPI value, custom value.
4. The proxy returns HAPI's response to the client (custom server is shadow-mode only).

### Success criteria

- **Zero differences** on all read and search operations for 1 week of real usage.
- Write operations (from Mirth Connect) are replayed to the custom server in shadow mode — verify `201`/`200` status codes match.

---

## 5. Performance Tests

Verify the custom server meets the latency targets in `performance-optimization.md`.

| Test | Method | Target (p95) |
|---|---|---|
| Single read | `GET /fhir/Patient/{id}` × 1000 | < 10ms |
| Identifier search | `GET /fhir/Patient?identifier=...` × 1000 | < 10ms |
| Contains search | `GET /fhir/Patient?family:contains=smi` × 1000 | < 50ms |
| Create | `POST /fhir/Patient` × 100 | < 30ms |
| Metadata | `GET /fhir/metadata` × 1000 | < 1ms |
| Concurrent reads | 20 parallel `GET /fhir/Patient/{id}` | < 20ms |

Use a tool like `hey`, `wrk`, or a Python script with `asyncio`/`aiohttp` for benchmarking.

---

## 6. Security Tests

Verify the protections defined in `security-vulnerability-prevention.md`.

| Test | Request | Expected |
|---|---|---|
| SQL injection in search | `GET /fhir/Patient?family='; DROP TABLE patients; --` | 200 with 0 results (parameterised query prevents injection) |
| SQL injection in ID | `GET /fhir/Patient/1;DROP TABLE patients` | 400 (invalid ID format) |
| Path traversal in ID | `GET /fhir/Patient/../../etc/passwd` | 400 |
| Oversized payload | `POST /fhir/Patient` with 2 MB body | 413 |
| Deeply nested JSON | `POST /fhir/Patient` with 100-level nesting | 400 |
| Unknown resource type | `GET /fhir/MedicationRequest` | 404 |
| Missing Content-Type | `POST /fhir/Patient` without Content-Type | 415 |
| XSS in resource | Store `<script>alert(1)</script>` in patient name, retrieve it | JSON is returned with `Content-Type: application/fhir+json` — browser won't execute |

---

## 7. Seed Data as Test Fixtures

The 5 seed resources in `seed/` are the primary test fixtures. Every integration test should reference them.

| Seed File | Key Properties to Assert |
|---|---|
| `patient.json` | IHI `8003608166690503`, Medicare `2428778132`, family `Smith`, given `Jane`, gender `female`, birthDate `1985-04-12` |
| `practitioner.json` | HPI-I `8003619900015717`, Medicare provider `2426621B`, family `Johnson`, given `Michael` |
| `organization.json` | ID `prelab-org`, HPI-O `8003627500000310`, ABN `51824753556`, name `PreLab Pathology Services Pty Ltd` |
| `location.json` | HPI-O `8003627500000328`, name contains `Sydney CBD`, managingOrganization → `Organization/prelab-org` |
| `activity-definition-fbc.json` | SNOMED `26604007`, LOINC `58410-2`, contains `SpecimenDefinition` with lavender cap |

---

## 8. Test Infrastructure Recommendations

### Test runner

Use the testing framework native to the chosen language:
- **Node.js/TypeScript:** Vitest or Jest with `supertest` for HTTP
- **Python:** pytest with `httpx` or `requests`
- **Java:** JUnit 5 with `RestAssured`
- **.NET:** xUnit with `HttpClient`

### CI pipeline

```
PR → Build → Unit Tests → Start Server → Integration Tests → Golden-File Tests → Security Tests → Performance Tests (nightly only)
```

### Test database

- Use a dedicated SQL Server database (e.g., `KestralFHIR_Test`).
- Wipe and re-seed before each test run.
- Never run tests against the development or production database.

---

## 9. Migration Checklist

Before switching clients from HAPI to the custom server:

- [ ] All integration tests pass (§2)
- [ ] All golden-file tests show zero differences (§3)
- [ ] Side-by-side tests run for 1 week with zero differences (§4)
- [ ] Performance tests meet targets (§5)
- [ ] Security tests all pass (§6)
- [ ] Seed script (`scripts/seed.py`) works against the custom server without modification
- [ ] Health check script (`scripts/health-check.py`) works against the custom server without modification
- [ ] PreLab frontend works by changing only the base URL
- [ ] Mirth Connect works by changing only the FHIR endpoint URL
