# Skill: FHIR R4 Server Implementation Scope

## Purpose

This skill defines the exact FHIR R4 surface area that the custom PreLab FHIR server must implement. It replaces HAPI FHIR JPA Server while maintaining the same external behaviour consumed by two clients: the PreLab React/TypeScript SPA (reads) and Mirth Connect (writes).

---

## FHIR Version

- **FHIR R4 (4.0.1)** — no other version needs to be supported.
- All resources use JSON encoding exclusively. XML support is not required.

---

## Resource Types

The server must store, retrieve, and search the following six resource types. No other resource types are required unless explicitly added later.

| Resource Type        | AU Profile                                                                 | Written By     | Read By  |
|----------------------|----------------------------------------------------------------------------|----------------|----------|
| Patient              | `http://hl7.org.au/fhir/core/StructureDefinition/au-core-patient`          | Mirth Connect  | PreLab   |
| Practitioner         | `http://hl7.org.au/fhir/core/StructureDefinition/au-core-practitioner`     | Mirth Connect  | PreLab   |
| Organization         | `http://hl7.org.au/fhir/core/StructureDefinition/au-core-organization`     | Mirth Connect  | PreLab   |
| Location             | `http://hl7.org.au/fhir/core/StructureDefinition/au-core-location`         | Mirth Connect  | PreLab   |
| ActivityDefinition   | `http://hl7.org.au/fhir/ereq/StructureDefinition/au-erequesting-patholabtest` | Seed script / Mirth Connect | PreLab |
| ServiceRequest       | *(AU eRequesting — profile TBD)*                                           | Mirth Connect  | PreLab   |

### Future resource types (not yet required)

- `DiagnosticReport` — when lab results are surfaced in PreLab
- `Observation` — individual result values within a DiagnosticReport
- `Binary` — scanned request forms, PDF reports (binary storage must be supported in the architecture even if the resource type is deferred)
- `SpecimenDefinition` — currently only appears as a `contained` resource inside ActivityDefinition; may become a standalone resource later

---

## FHIR Interactions (REST API)

### Per-resource interactions

| Interaction | Required | Notes |
|-------------|----------|-------|
| `read`      | Yes      | `GET /fhir/{Type}/{id}` — used by PreLab to fetch a specific resource |
| `vread`     | No       | Version-specific read — not currently used |
| `update`    | Yes      | `PUT /fhir/{Type}/{id}` — used by Mirth Connect and seed script (upsert semantics) |
| `create`    | Yes      | `POST /fhir/{Type}` — used by Mirth Connect for new resources without a predetermined ID |
| `delete`    | Yes (dev) | `DELETE /fhir/{Type}/{id}` — needed for dev cleanup; may be disabled in production |
| `search`    | Yes      | `GET /fhir/{Type}?params` — used extensively by PreLab |
| `patch`     | No       | Not currently used |
| `history`   | No       | Not currently used |

### System-level interactions

| Interaction            | Required | Notes |
|------------------------|----------|-------|
| `capabilities`         | Yes      | `GET /fhir/metadata` — must return a valid `CapabilityStatement` declaring R4, supported resources, and search parameters |
| `batch` / `transaction`| No       | Not currently used by either client |
| `$export` (Bulk Data)  | Deferred | Currently enabled in HAPI for data migration purposes; the custom server can defer this |
| `$expunge`             | No       | Dev convenience in HAPI; not required in the custom server |

---

## Search Parameters

The PreLab frontend uses the following search queries. The custom server must support these specific search parameters and modifiers.

### Patient

| Parameter           | Type      | Example                                      | Notes |
|---------------------|-----------|----------------------------------------------|-------|
| `family`            | string    | `Patient?family=Smith`                       | Exact prefix match (default FHIR behaviour) |
| `family:contains`   | string    | `Patient?family:contains=smi`                | **Required** — powers search-as-you-type |
| `given`             | string    | `Patient?given=Jane`                         | |
| `given:contains`    | string    | `Patient?given:contains=jan`                 | **Required** |
| `birthdate`         | date      | `Patient?birthdate=1985-04-12`               | |
| `identifier`        | token     | `Patient?identifier=http://ns.electronichealth.net.au/id/hi/ihi/1.0\|8003608166690503` | IHI, Medicare lookup |
| `gender`            | token     | `Patient?gender=female`                      | |
| `_id`               | token     | `Patient?_id=abc123`                         | |

### Practitioner

| Parameter           | Type      | Example                                      |
|---------------------|-----------|----------------------------------------------|
| `family`            | string    | `Practitioner?family=Johnson`                |
| `family:contains`   | string    | `Practitioner?family:contains=john`          |
| `given`             | string    | `Practitioner?given=Michael`                 |
| `identifier`        | token     | `Practitioner?identifier=http://ns.electronichealth.net.au/id/medicare-provider-number\|2426621B` |
| `_id`               | token     | `Practitioner?_id=abc123`                    |

### Organization

| Parameter           | Type      | Example                                      |
|---------------------|-----------|----------------------------------------------|
| `name`              | string    | `Organization?name=PreLab`                   |
| `name:contains`     | string    | `Organization?name:contains=pre`             |
| `identifier`        | token     | `Organization?identifier=http://ns.electronichealth.net.au/id/hi/hpio/1.0\|8003627500000310` |
| `active`            | token     | `Organization?active=true`                   |
| `_id`               | token     | `Organization?_id=prelab-org`                |

### Location

| Parameter           | Type      | Example                                      |
|---------------------|-----------|----------------------------------------------|
| `name`              | string    | `Location?name=Sydney`                       |
| `name:contains`     | string    | `Location?name:contains=syd`                 |
| `status`            | token     | `Location?status=active`                     |
| `organization`      | reference | `Location?organization=Organization/prelab-org` |
| `_id`               | token     | `Location?_id=abc123`                        |

### ActivityDefinition

| Parameter           | Type      | Example                                      |
|---------------------|-----------|----------------------------------------------|
| `name`              | string    | `ActivityDefinition?name=FullBloodCount`     |
| `title:contains`    | string    | `ActivityDefinition?title:contains=blood`    |
| `status`            | token     | `ActivityDefinition?status=active`           |
| `code`              | token     | `ActivityDefinition?code=http://snomed.info/sct\|26604007` |
| `_id`               | token     | `ActivityDefinition?_id=abc123`              |

### ServiceRequest

| Parameter           | Type      | Example                                      |
|---------------------|-----------|----------------------------------------------|
| `patient`           | reference | `ServiceRequest?patient=Patient/abc123`      |
| `requester`         | reference | `ServiceRequest?requester=Practitioner/xyz`  |
| `status`            | token     | `ServiceRequest?status=active`               |
| `intent`            | token     | `ServiceRequest?intent=order`                |
| `code`              | token     | `ServiceRequest?code=http://snomed.info/sct\|26604007` |
| `_id`               | token     | `ServiceRequest?_id=abc123`                  |

### Global search parameters (all resource types)

| Parameter           | Behaviour                                        |
|---------------------|--------------------------------------------------|
| `_count`            | Pagination page size (default: 20, max: 200)     |
| `_offset`           | Pagination offset                                |
| `_sort`             | Sort by a supported search parameter             |
| `_include`          | Include referenced resources in the Bundle       |
| `_revinclude`       | Include resources that reference this resource    |
| `_format`           | Content negotiation (`json` only for now)        |

---

## Australian Identifier Systems

The server must correctly store and enable token-based search on these identifier systems. No validation of identifier format is required (Mirth Connect validates before writing).

| Identifier   | System URI                                                    | Used On         |
|--------------|---------------------------------------------------------------|-----------------|
| IHI          | `http://ns.electronichealth.net.au/id/hi/ihi/1.0`            | Patient         |
| Medicare     | `http://ns.electronichealth.net.au/id/medicare-number`        | Patient         |
| HPI-I        | `http://ns.electronichealth.net.au/id/hi/hpii/1.0`           | Practitioner    |
| HPI-O        | `http://ns.electronichealth.net.au/id/hi/hpio/1.0`           | Organization, Location |
| Medicare Provider No. | `http://ns.electronichealth.net.au/id/medicare-provider-number` | Practitioner |
| ABN          | `http://hl7.org.au/id/abn`                                   | Organization    |

---

## Database

- **Engine:** Microsoft SQL Server (KestralFHIR database on the host)
- **Connection:** JDBC via `host.docker.internal` from Docker; localhost from host
- **Auth:** SQL Authentication (`fhir_user` / password from `.env`)
- **Encryption:** TLS enabled (`encrypt=true;trustServerCertificate=true`)
- **Schema ownership:** The custom server owns its schema design — it does not need to replicate HAPI's internal tables. Design a clean schema optimised for the resource types and search parameters listed above.
- **Existing HAPI tables:** May coexist in the same database during migration. Use a separate schema or table prefix to avoid conflicts.

---

## Response Format Requirements

- **Content-Type:** `application/fhir+json` (with `charset=utf-8`)
- **Pretty-print:** Enabled by default in dev (configurable)
- **OperationOutcome:** Return standard FHIR `OperationOutcome` resources for all errors (4xx, 5xx)
- **Bundle:** Search results must be returned as FHIR `Bundle` with `type: searchset`, including `total` count and pagination `link` entries (`self`, `next`, `previous`)
- **ETag / Last-Modified:** Not currently required but desirable for caching

---

## CORS

- **Dev:** Allow all origins (`*`), all standard FHIR headers, credentials allowed
- **Production:** Restrict to PreLab frontend origin and Mirth Connect origin

---

## Server Identity

The `CapabilityStatement` (`GET /fhir/metadata`) must declare:

```json
{
  "resourceType": "CapabilityStatement",
  "status": "active",
  "fhirVersion": "4.0.1",
  "format": ["json"],
  "software": {
    "name": "PreLab FHIR Server",
    "version": "2.0.0"
  },
  "rest": [
    {
      "mode": "server",
      "resource": [
        // ... one entry per supported resource type with supported interactions and search params
      ]
    }
  ]
}
```

---

## What Is Explicitly NOT Required

These HAPI features do not need to be replicated:

- XML encoding support
- Subscriptions (resthook, websocket)
- Partitioning / multi-tenancy
- Elasticsearch / Lucene indexing
- Flyway migrations (the custom server manages its own schema)
- FHIR Narrative generation
- Profile validation at write time (Mirth Connect validates before sending)
- Batch/transaction Bundles
- GraphQL
- SMART on FHIR / OAuth2 (deferred to a separate auth layer)

---

## Deployment Model

- Docker container exposing port 8080 internally, mapped to 8090 on the host
- Configuration via environment variables (same pattern as current `docker-compose.yml`)
- Stateless container — all data lives in SQL Server
- Health check endpoint: `GET /fhir/metadata` returning HTTP 200

---

## Migration Path

1. Build custom server implementing this scope against the same SQL Server database (separate schema/tables)
2. Run both HAPI and custom server side-by-side during validation
3. Use HAPI's `$export` or direct SQL queries to migrate existing data
4. Switch PreLab frontend and Mirth Connect to the custom server's endpoint
5. Decommission HAPI
