# Skill: FHIR R4 Protocol Conformance

## Purpose

This skill specifies the exact FHIR R4 REST protocol behaviours the custom PreLab server must implement. It goes beyond the scope file (which says *what* to support) to define *exactly how* each interaction must behave, with concrete request/response examples. Getting any of these wrong will silently break the PreLab frontend or Mirth Connect.

Reference specification: [HL7 FHIR R4 RESTful API](https://hl7.org/fhir/R4/http.html)

---

## 1. Content Negotiation

### Request headers

| Header | Required Values | Behaviour |
|---|---|---|
| `Content-Type` | `application/fhir+json` or `application/json` | Accept both; reject all others with `415` |
| `Accept` | `application/fhir+json`, `application/json`, `*/*`, or missing | Default to JSON. If `Accept` requests XML, return `406 Not Acceptable` |

### `_format` parameter

The `_format` query parameter overrides the `Accept` header:

```
GET /fhir/Patient/123?_format=json          → application/fhir+json
GET /fhir/Patient/123?_format=application/fhir+json → application/fhir+json
GET /fhir/Patient/123?_format=xml           → 406 Not Acceptable
```

### Response Content-Type

Always return:
```
Content-Type: application/fhir+json; charset=utf-8
```

---

## 2. Read Interaction

```
GET /fhir/{Type}/{id}
```

### Success (200)

```http
GET /fhir/Patient/abc123

HTTP/1.1 200 OK
Content-Type: application/fhir+json; charset=utf-8
ETag: W/"3"
Last-Modified: Tue, 08 Apr 2026 06:38:14 GMT

{
  "resourceType": "Patient",
  "id": "abc123",
  "meta": {
    "versionId": "3",
    "lastUpdated": "2026-04-08T06:38:14.000+00:00",
    "profile": ["http://hl7.org.au/fhir/core/StructureDefinition/au-core-patient"]
  },
  ...
}
```

### Key rules

- `meta.versionId` is a string (not an integer), even though internally it's stored as an integer.
- `meta.lastUpdated` must be in FHIR `instant` format: `YYYY-MM-DDThh:mm:ss.sss+00:00` (with timezone offset, not `Z`). Both `+00:00` and `Z` are valid FHIR instants, but be consistent.
- `ETag` must be a weak ETag: `W/"versionId"` (with quotes inside the header value).
- The `id` field in the resource body must match the URL `{id}`.

### Not found (404)

```http
GET /fhir/Patient/nonexistent

HTTP/1.1 404 Not Found
Content-Type: application/fhir+json; charset=utf-8

{
  "resourceType": "OperationOutcome",
  "issue": [{
    "severity": "error",
    "code": "not-found",
    "diagnostics": "Resource Patient/nonexistent not found"
  }]
}
```

### Gone (410) — for soft-deleted resources

```http
GET /fhir/Patient/deleted123

HTTP/1.1 410 Gone
Content-Type: application/fhir+json; charset=utf-8

{
  "resourceType": "OperationOutcome",
  "issue": [{
    "severity": "error",
    "code": "deleted",
    "diagnostics": "Resource Patient/deleted123 has been deleted"
  }]
}
```

---

## 3. Create Interaction

```
POST /fhir/{Type}
```

### Success (201)

```http
POST /fhir/Patient
Content-Type: application/fhir+json

{ "resourceType": "Patient", "name": [{"family": "Smith"}] }

HTTP/1.1 201 Created
Content-Type: application/fhir+json; charset=utf-8
Location: http://localhost:8090/fhir/Patient/server-assigned-id/_history/1
ETag: W/"1"
Last-Modified: Tue, 08 Apr 2026 06:38:14 GMT

{
  "resourceType": "Patient",
  "id": "server-assigned-id",
  "meta": {
    "versionId": "1",
    "lastUpdated": "2026-04-08T06:38:14.000+00:00"
  },
  ...
}
```

### Key rules

- The server assigns the `id` — ignore any `id` in the request body for `POST`.
- The `Location` header must contain the full URL including `/_history/{versionId}`.
- Return status `201 Created`, not `200 OK`.
- The response body contains the resource as stored (with server-assigned `id` and `meta`).

---

## 4. Update Interaction (Upsert)

```
PUT /fhir/{Type}/{id}
```

### Update existing (200)

```http
PUT /fhir/Patient/abc123
Content-Type: application/fhir+json

{ "resourceType": "Patient", "id": "abc123", "name": [{"family": "Smith-Jones"}] }

HTTP/1.1 200 OK
Content-Type: application/fhir+json; charset=utf-8
ETag: W/"4"
Last-Modified: Tue, 08 Apr 2026 06:40:00 GMT
```

### Create via upsert (201)

If the `id` does not exist, create it (this is how the seed script and Mirth Connect work):

```http
PUT /fhir/Organization/prelab-org
Content-Type: application/fhir+json

{ "resourceType": "Organization", "id": "prelab-org", ... }

HTTP/1.1 201 Created
Location: http://localhost:8090/fhir/Organization/prelab-org/_history/1
ETag: W/"1"
```

### Key rules

- `PUT` is **idempotent** — sending the same request twice produces the same result (though `versionId` increments).
- The `id` in the URL must match the `id` in the body. If they differ, return `400`.
- If the `id` in the body is absent, use the URL `id`.
- Return `200 OK` for updates, `201 Created` for new resources (upsert).
- **Mirth Connect and the seed script rely on upsert semantics.** The server MUST support creating a resource via `PUT` when the `id` doesn't exist yet.

---

## 5. Delete Interaction

```
DELETE /fhir/{Type}/{id}
```

### Success (200 or 204)

```http
DELETE /fhir/Patient/abc123

HTTP/1.1 200 OK
Content-Type: application/fhir+json; charset=utf-8

{
  "resourceType": "OperationOutcome",
  "issue": [{
    "severity": "information",
    "code": "informational",
    "diagnostics": "Resource Patient/abc123 has been deleted"
  }]
}
```

### Key rules

- Deleting a non-existent resource returns `200` or `204` (idempotent — not `404`). This is FHIR spec behaviour.
- Subsequent `GET` requests for the deleted resource return `410 Gone`.
- Prefer soft delete (as specified in the security skill).

---

## 6. Search Interaction

```
GET /fhir/{Type}?param1=value1&param2=value2
```

### Success — results found

```http
GET /fhir/Patient?family:contains=smi&_count=2

HTTP/1.1 200 OK
Content-Type: application/fhir+json; charset=utf-8

{
  "resourceType": "Bundle",
  "type": "searchset",
  "total": 5,
  "link": [
    {
      "relation": "self",
      "url": "http://localhost:8090/fhir/Patient?family:contains=smi&_count=2&_offset=0"
    },
    {
      "relation": "next",
      "url": "http://localhost:8090/fhir/Patient?family:contains=smi&_count=2&_offset=2"
    }
  ],
  "entry": [
    {
      "fullUrl": "http://localhost:8090/fhir/Patient/abc123",
      "resource": { "resourceType": "Patient", "id": "abc123", ... },
      "search": { "mode": "match" }
    },
    {
      "fullUrl": "http://localhost:8090/fhir/Patient/def456",
      "resource": { "resourceType": "Patient", "id": "def456", ... },
      "search": { "mode": "match" }
    }
  ]
}
```

### Success — no results

```http
GET /fhir/Patient?family=Nonexistent

HTTP/1.1 200 OK

{
  "resourceType": "Bundle",
  "type": "searchset",
  "total": 0,
  "link": [
    {
      "relation": "self",
      "url": "http://localhost:8090/fhir/Patient?family=Nonexistent&_count=20&_offset=0"
    }
  ],
  "entry": []
}
```

**Critical:** An empty search result is `200 OK` with an empty Bundle, NOT `404`.

### Bundle structure rules

- `Bundle.type` must be `"searchset"`.
- `Bundle.total` is the total number of matching resources (not the page size).
- `Bundle.link` must always include `"self"`. Include `"next"` only when there are more pages. Include `"previous"` only when `_offset > 0`.
- Every `Bundle.entry` must have `fullUrl` (the absolute URL of the resource) and `search.mode` (`"match"` for direct matches, `"include"` for `_include` results).
- Pagination links must include all original search parameters plus `_count` and `_offset`.

---

## 7. Search Parameter Types

### String search (default behaviour)

FHIR string search uses **case-insensitive prefix matching** by default:

```
Patient?family=Smi     → matches "Smith", "Smitha", "SMITH" — NOT "Blacksmith"
Patient?family=smith   → matches "Smith", "SMITH", "smith"
```

SQL equivalent: `WHERE LOWER(family_name) LIKE LOWER(@term) + '%'`

### String search with `:contains` modifier

Case-insensitive substring match:

```
Patient?family:contains=smi  → matches "Smith", "Blacksmith", "SMITHA"
```

SQL equivalent: `WHERE LOWER(family_name) LIKE '%' + LOWER(@term) + '%'`

### String search with `:exact` modifier

Case-sensitive, full-value match:

```
Patient?family:exact=Smith   → matches "Smith" — NOT "smith", "SMITH", "Smithson"
```

SQL equivalent: `WHERE family_name = @term` (with case-sensitive collation)

### Token search

Token parameters match on `system|value`, `|value`, or `value`:

```
Patient?identifier=http://ns.electronichealth.net.au/id/hi/ihi/1.0|8003608166690503
  → Match where system = 'http://...ihi/1.0' AND value = '8003608166690503'

Patient?identifier=|8003608166690503
  → Match where system IS NULL AND value = '8003608166690503'

Patient?identifier=8003608166690503
  → Match where value = '8003608166690503' (any system)

Patient?gender=female
  → Match where value = 'female' (gender is a simple token, no system)
```

**Parsing rules for token parameters:**
1. If the value contains `|`, split on the FIRST `|` only: left = system, right = value.
2. If system is empty (e.g., `|value`), match where system is null/empty.
3. If there is no `|`, match on value only (any system).

### Date search

Date parameters support precision-based matching:

```
Patient?birthdate=1985-04-12   → exact date match
Patient?birthdate=1985-04      → any date in April 1985
Patient?birthdate=1985         → any date in 1985
```

Date comparisons with prefixes:

```
Patient?birthdate=ge1985-01-01  → greater than or equal to
Patient?birthdate=le1990-12-31  → less than or equal to
Patient?birthdate=gt1985-04-12  → strictly greater than
Patient?birthdate=lt1985-04-12  → strictly less than
```

| Prefix | Meaning |
|--------|---------|
| `eq` (default) | Equal (with precision matching) |
| `ne` | Not equal |
| `gt` | Greater than |
| `lt` | Less than |
| `ge` | Greater than or equal |
| `le` | Less than or equal |

### Reference search

Reference parameters accept relative or absolute references:

```
Location?organization=Organization/prelab-org         → relative reference
Location?organization=http://localhost:8090/fhir/Organization/prelab-org  → absolute
ServiceRequest?patient=Patient/abc123
```

When processing: extract the resource type and ID from the reference value. Match against the stored reference in the resource JSON.

---

## 8. The `_include` Parameter

`_include` adds referenced resources to the search Bundle.

```
GET /fhir/Location?status=active&_include=Location:organization
```

This returns all active Locations, plus the Organization resources they reference via `managingOrganization`.

### Format

```
_include={SourceType}:{searchParam}
_include={SourceType}:{searchParam}:{TargetType}
```

### Response

Included resources are added to `Bundle.entry` with `search.mode` = `"include"`:

```json
{
  "resourceType": "Bundle",
  "type": "searchset",
  "total": 1,
  "entry": [
    {
      "fullUrl": "http://localhost:8090/fhir/Location/loc1",
      "resource": { "resourceType": "Location", ... },
      "search": { "mode": "match" }
    },
    {
      "fullUrl": "http://localhost:8090/fhir/Organization/prelab-org",
      "resource": { "resourceType": "Organization", ... },
      "search": { "mode": "include" }
    }
  ]
}
```

### Rules

- `Bundle.total` counts only `match` entries, not `include` entries.
- Deduplicate included resources — if two Locations reference the same Organization, include it once.
- Do NOT support `_include=*` (wildcard) — require the explicit search parameter name.
- Do NOT support recursive includes (`_include:iterate`).

---

## 9. The `_revinclude` Parameter

`_revinclude` adds resources that reference the search results.

```
GET /fhir/Patient/abc123?_revinclude=ServiceRequest:patient
```

Returns the Patient plus all ServiceRequests that reference that Patient.

### Rules

Same Bundle structure as `_include` but the direction is reversed. Included resources have `search.mode` = `"include"`.

---

## 10. The `_sort` Parameter

```
GET /fhir/Patient?_sort=family            → ascending by family name
GET /fhir/Patient?_sort=-family           → descending by family name
GET /fhir/Patient?_sort=family,-birthdate → ascending family, then descending birthdate
```

### Rules

- Prefix `-` means descending.
- Multiple sort keys are comma-separated.
- Only search parameters listed in `fhir-server-scope.md` can be used for sorting. Return `400` for unsupported sort parameters.
- Default sort (when `_sort` is absent): by `_lastUpdated` descending (most recently modified first) or by internal ID. Be consistent.

---

## 11. CapabilityStatement

```
GET /fhir/metadata
```

Must return a valid FHIR `CapabilityStatement` resource. This is used by:
- The health check script (checks for HTTP 200)
- FHIR client libraries that auto-discover server capabilities
- Other FHIR servers during federation (not currently used but good practice)

### Minimum required fields

```json
{
  "resourceType": "CapabilityStatement",
  "status": "active",
  "date": "2026-04-08",
  "kind": "instance",
  "fhirVersion": "4.0.1",
  "format": ["json"],
  "implementation": {
    "description": "PreLab FHIR Server",
    "url": "http://localhost:8090/fhir"
  },
  "software": {
    "name": "PreLab FHIR Server",
    "version": "2.0.0"
  },
  "rest": [{
    "mode": "server",
    "resource": [
      {
        "type": "Patient",
        "profile": "http://hl7.org.au/fhir/core/StructureDefinition/au-core-patient",
        "interaction": [
          { "code": "read" },
          { "code": "create" },
          { "code": "update" },
          { "code": "delete" },
          { "code": "search-type" }
        ],
        "searchParam": [
          { "name": "family", "type": "string" },
          { "name": "given", "type": "string" },
          { "name": "birthdate", "type": "date" },
          { "name": "identifier", "type": "token" },
          { "name": "gender", "type": "token" },
          { "name": "_id", "type": "token" }
        ]
      }
      // ... one entry per supported resource type
    ]
  }]
}
```

### Rules

- `fhirVersion` must be `"4.0.1"` (the string, not a number).
- Every resource type listed in `fhir-server-scope.md` must appear in `rest[0].resource`.
- Every search parameter the server supports must appear in `searchParam` for its resource type.
- The CapabilityStatement itself is not versioned or stored in the database — generate it at startup and cache in memory.

---

## 12. OperationOutcome Error Format

All error responses must return a FHIR `OperationOutcome`. Never return plain text, HTML, or non-FHIR JSON.

### Issue severity codes

| Severity | Use For |
|---|---|
| `fatal` | Server cannot continue (rare) |
| `error` | Request failed — client must fix something |
| `warning` | Request succeeded but with caveats |
| `information` | Informational (e.g., successful delete confirmation) |

### Issue type codes (commonly used)

| Code | HTTP Status | Example |
|---|---|---|
| `not-found` | 404 | Resource doesn't exist |
| `deleted` | 410 | Resource was deleted |
| `invalid` | 400 | Bad search parameter, malformed JSON |
| `required` | 400 | Missing required field |
| `not-supported` | 404/405 | Unsupported resource type or method |
| `conflict` | 409 | Version conflict |
| `throttled` | 429 | Rate limit exceeded |
| `exception` | 500 | Unhandled server error |
| `timeout` | 408 | Request timed out |
| `security` | 401/403 | Auth failure |

### Multiple issues

An OperationOutcome can contain multiple issues:

```json
{
  "resourceType": "OperationOutcome",
  "issue": [
    {
      "severity": "error",
      "code": "invalid",
      "diagnostics": "Unknown search parameter 'foo' for resource type Patient"
    },
    {
      "severity": "error",
      "code": "invalid",
      "diagnostics": "Unknown search parameter 'bar' for resource type Patient"
    }
  ]
}
```

---

## 13. HTTP Method Routing

| Path | GET | POST | PUT | DELETE | OPTIONS |
|---|---|---|---|---|---|
| `/fhir/metadata` | CapabilityStatement | 405 | 405 | 405 | CORS preflight |
| `/fhir/{Type}` | Search | Create | 405 | 405 | CORS preflight |
| `/fhir/{Type}/{id}` | Read | 405 | Update | Delete | CORS preflight |

- `HEAD` should mirror `GET` behaviour (return headers only, no body).
- `PATCH` returns `405 Method Not Allowed`.
- Any method on an unsupported resource type returns `404 Not Found`.

---

## 14. ID Format

- Server-assigned IDs (from `POST`): Use UUID v4 without hyphens, or a short random alphanumeric string (e.g., `a1b2c3d4`). FHIR allows `[A-Za-z0-9\-\.]{1,64}`.
- Client-supplied IDs (from `PUT`): Accept any string matching the FHIR regex `[A-Za-z0-9\-\.]{1,64}`. Reject others with `400`.
- IDs are **case-sensitive** in FHIR. `Patient/ABC` and `Patient/abc` are different resources.

---

## 15. Contained Resources

Some resources include `contained` resources (e.g., ActivityDefinition contains a SpecimenDefinition). Rules:

- Store contained resources as part of the parent resource JSON. Do not extract them into separate tables.
- Contained resources are NOT independently searchable or addressable via `GET`.
- Contained resources are referenced using fragment references: `"reference": "#specimen-requirement"`.
- When returning the parent resource, always include its contained resources.

---

## 16. `meta.profile` Handling

Resources declare which AU profile they conform to:

```json
"meta": {
  "profile": ["http://hl7.org.au/fhir/core/StructureDefinition/au-core-patient"]
}
```

### Rules

- **Preserve** the `meta.profile` array as submitted by the client. Do not strip or modify it.
- **Do not validate** resources against the declared profile at write time (as per scope — Mirth Connect handles validation).
- **Do not reject** resources that have no `meta.profile`.
- The server adds `meta.versionId` and `meta.lastUpdated` but must not alter `meta.profile`.
