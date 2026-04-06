# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What This Is

PreLab FHIR Server — a private, self-hosted HAPI FHIR R4 server for the PreLab pathology collection centre application. Uses Docker with an embedded H2 database (dev) and is configured for Australian FHIR profiles (AU Core 1.0.0, AU eRequesting 1.0.0). This is infrastructure only — no application code to build/test/lint.

## Common Commands

```bash
# Start the server
docker compose up -d

# Watch startup logs (~30-60s first start)
docker compose logs -f hapi-fhir

# Verify server health
./scripts/health-check.sh          # Mac/Linux/WSL
python scripts/health-check.py     # Windows

# Seed sample data (must re-run after every restart — H2 data is ephemeral)
./scripts/seed.sh                  # Mac/Linux/WSL
python scripts/seed.py             # Windows

# Load AU profiles (cached in .au-profiles-cache/)
./scripts/load-au-profiles.sh      # Mac/Linux/WSL
python scripts/load-au-profiles.py # Windows

# Stop (H2 data is lost)
docker compose down
```

FHIR endpoint: `http://localhost:8090/fhir`
HAPI web UI: `http://localhost:8090`

## Architecture

PLS Database (lab system) -> Mirth Connect (transforms to FHIR R4) -> **HAPI FHIR Server (this repo, port 8090)** -> PreLab React/TypeScript SPA

This repo only contains the HAPI FHIR server configuration and seed data. Mirth Connect and the PreLab frontend are separate projects.

## Key Configuration

- Server config: `hapi-config/application.yaml` (mounted read-only into the Docker container)
- `spring.main.allow-circular-references: true` is required — HAPI depends on circular bean references
- Elasticsearch auto-config is explicitly excluded (no ES in this stack)
- CORS allows all origins (dev only)
- Profile validation is off by default (`validate_requests_enabled: false`) — enable causes significant performance impact

## Seed Data

Resources in `seed/` use `PUT` (upsert) via the seed script, so re-running is safe. All resources conform to AU Core or AU eRequesting profiles. Key Australian identifier systems:

- IHI: `http://ns.electronichealth.net.au/id/hi/ihi/1.0`
- Medicare: `http://ns.electronichealth.net.au/id/medicare-number`
- HPI-I: `http://ns.electronichealth.net.au/id/hi/hpii/1.0`
- HPI-O: `http://ns.electronichealth.net.au/id/hi/hpio/1.0`
- Medicare provider number: `http://ns.electronichealth.net.au/id/medicare-provider-number`

## Important Notes

- H2 data does not survive container restarts — always re-seed after `docker compose down/up`
- The HAPI Docker image is distroless (no shell/curl inside container) — health checks must run from the host
- Scripts require `curl` and `python`; use Git Bash on Windows for `.sh` scripts
- Docker needs at least 2 GB RAM allocated for HAPI to start reliably
- Production will use SQL Server, but the MSSQL JDBC driver is not in the HAPI image — a custom image or volume mount is needed
