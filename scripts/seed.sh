#!/usr/bin/env bash
# seed.sh — Posts all FHIR resources from ../seed/ to the HAPI FHIR server.
# Usage: ./seed.sh [BASE_URL]
# Default BASE_URL: http://localhost:8090/fhir
#
# NOTE: For Windows compatibility, prefer the Python version:
#   python scripts/seed.py [BASE_URL]

set -euo pipefail

BASE_URL="${1:-http://localhost:8090/fhir}"
SEED_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../seed" && pwd)"

GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m'

pass=0
fail=0

# Use python instead of jq (jq may not be installed on Windows)
json_get() {
  python -c "
import json, sys
with open(sys.argv[1]) as f:
    d = json.load(f)
print(d.get(sys.argv[2], ''))
" "$1" "$2" 2>/dev/null || echo ""
}

post_resource() {
  local file="$1"
  local filename
  filename="$(basename "$file")"

  # Derive the resource type from the JSON
  local resource_type
  resource_type="$(json_get "$file" resourceType)"

  if [[ -z "$resource_type" ]]; then
    echo -e "${RED}  SKIP${NC}  $filename — could not read resourceType"
    fail=$((fail + 1))
    return
  fi

  # Use the id field for PUT (upsert), fall back to POST if no id
  local resource_id
  resource_id="$(json_get "$file" id)"

  local http_status
  if [[ -n "$resource_id" ]]; then
    http_status=$(curl -s -o /dev/null -w "%{http_code}" \
      -X PUT \
      -H "Content-Type: application/fhir+json" \
      -H "Accept: application/fhir+json" \
      --data-binary "@$file" \
      "${BASE_URL}/${resource_type}/${resource_id}")
  else
    http_status=$(curl -s -o /dev/null -w "%{http_code}" \
      -X POST \
      -H "Content-Type: application/fhir+json" \
      -H "Accept: application/fhir+json" \
      --data-binary "@$file" \
      "${BASE_URL}/${resource_type}")
  fi

  if [[ "$http_status" =~ ^2 ]]; then
    echo -e "${GREEN}  OK${NC}    $filename → $resource_type (HTTP $http_status)"
    pass=$((pass + 1))
  else
    echo -e "${RED}  FAIL${NC}  $filename → $resource_type (HTTP $http_status)"
    fail=$((fail + 1))
  fi
}

echo ""
echo "PreLab FHIR Server — Seed Script"
echo "Base URL : $BASE_URL"
echo "Seed dir : $SEED_DIR"
echo "----------------------------------------"

# Wait for server to be ready
echo "Waiting for FHIR server..."
for i in $(seq 1 20); do
  if curl -sf "${BASE_URL}/metadata" -o /dev/null 2>&1; then
    echo -e "${GREEN}Server is ready.${NC}"
    break
  fi
  if [[ $i -eq 20 ]]; then
    echo -e "${RED}Server did not become ready after 20 attempts. Aborting.${NC}"
    exit 1
  fi
  echo "  Attempt $i/20 — retrying in 5s..."
  sleep 5
done

echo ""

# Post Organization first (other resources reference it)
for file in "$SEED_DIR"/organization*.json; do
  [[ -f "$file" ]] && post_resource "$file"
done

# Post remaining resources
for file in "$SEED_DIR"/*.json; do
  [[ -f "$file" ]] || continue
  # Skip organizations already posted
  [[ "$(basename "$file")" == organization* ]] && continue
  post_resource "$file"
done

echo ""
echo "----------------------------------------"
echo -e "Results: ${GREEN}$pass passed${NC}, ${RED}$fail failed${NC}"
echo ""

[[ $fail -eq 0 ]]
