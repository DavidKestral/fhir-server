#!/usr/bin/env bash
# health-check.sh — Verifies the HAPI FHIR server is running and reports its FHIR version.
# Usage: ./health-check.sh [BASE_URL]
# Default BASE_URL: http://localhost:8090/fhir
#
# NOTE: For Windows compatibility, prefer the Python version:
#   python scripts/health-check.py [BASE_URL]

set -euo pipefail

BASE_URL="${1:-http://localhost:8090/fhir}"

GREEN='\033[0;32m'
RED='\033[0;31m'
NC='\033[0m'

echo ""
echo "PreLab FHIR Server — Health Check"
echo "Base URL: $BASE_URL"
echo "----------------------------------------"

# Fetch CapabilityStatement
RESPONSE=$(curl -sf \
  -H "Accept: application/fhir+json" \
  "${BASE_URL}/metadata" 2>&1) || {
  echo -e "${RED}FAIL${NC}  Could not reach $BASE_URL/metadata"
  echo "      Is the server running? Try: docker compose up -d"
  exit 1
}

read_json() {
  python -c "
import json, sys
d = json.loads(sys.stdin.read())
path = sys.argv[1].split('.')
for k in path:
    if isinstance(d, list):
        d = [i.get(k, {}) if isinstance(i, dict) else {} for i in d]
    else:
        d = d.get(k, 'unknown')
print(d)
" "$1"
}

FHIR_VERSION=$(echo "$RESPONSE" | read_json fhirVersion)
SOFTWARE_NAME=$(echo "$RESPONSE" | read_json software.name)
SOFTWARE_VERSION=$(echo "$RESPONSE" | read_json software.version)
RESOURCE_COUNT=$(echo "$RESPONSE" | python -c "
import json, sys
d = json.loads(sys.stdin.read())
types = [r['type'] for rest in d.get('rest', []) for r in rest.get('resource', [])]
print(len(types))
")

echo -e "${GREEN}OK${NC}    Server is up"
echo "      Software     : $SOFTWARE_NAME $SOFTWARE_VERSION"
echo "      FHIR version : $FHIR_VERSION"
echo "      Resources    : $RESOURCE_COUNT resource types supported"
echo ""

# Quick sanity — confirm R4
if [[ "$FHIR_VERSION" == "4.0.1" ]]; then
  echo -e "${GREEN}PASS${NC}  FHIR R4 (4.0.1) confirmed"
else
  echo -e "${RED}WARN${NC}  Expected FHIR 4.0.1, got: $FHIR_VERSION"
fi

echo ""
