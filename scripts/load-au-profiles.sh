#!/usr/bin/env bash
# load-au-profiles.sh — Downloads AU Core and AU eRequesting StructureDefinitions
#                        and uploads them to the HAPI FHIR server.
# Usage: ./load-au-profiles.sh [BASE_URL]
# Default BASE_URL: http://localhost:8090/fhir
#
# NOTE: For Windows compatibility, prefer the Python version:
#   python scripts/load-au-profiles.py [BASE_URL]

set -euo pipefail

BASE_URL="${1:-http://localhost:8090/fhir}"
WORK_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/../.au-profiles-cache"

GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m'

mkdir -p "$WORK_DIR"

pass=0
fail=0
skip=0

# ---------------------------------------------------------------------------
# Package download URLs
# AU Core 1.0.0: https://hl7.org.au/fhir/core/1.0.0/
# AU eRequesting 1.0.0: https://hl7.org.au/fhir/ereq/1.0.0/
# ---------------------------------------------------------------------------
declare -A PACKAGES=(
  ["au-core"]="https://hl7.org.au/fhir/core/1.0.0/package.tgz"
  ["au-ereq"]="https://hl7.org.au/fhir/ereq/1.0.0/package.tgz"
)

# Use python instead of jq (jq may not be installed on Windows)
json_get() {
  python -c "
import json, sys
with open(sys.argv[1]) as f:
    d = json.load(f)
print(d.get(sys.argv[2], ''))
" "$1" "$2" 2>/dev/null || echo ""
}

upload_resource() {
  local file="$1"
  local resource_type
  resource_type="$(json_get "$file" resourceType)"

  # Only upload conformance resources
  case "$resource_type" in
    StructureDefinition|ValueSet|CodeSystem|SearchParameter|OperationDefinition|CapabilityStatement|NamingSystem)
      ;;
    *)
      skip=$((skip + 1))
      return
      ;;
  esac

  local resource_id
  resource_id="$(json_get "$file" id)"

  local http_status
  if [[ -n "$resource_id" ]]; then
    http_status=$(curl -s -o /dev/null -w "%{http_code}" \
      -X PUT \
      -H "Content-Type: application/fhir+json" \
      -H "Accept: application/fhir+json" \
      --data-binary "@$file" \
      "${BASE_URL}/${resource_type}/${resource_id}" 2>/dev/null)
  else
    http_status=$(curl -s -o /dev/null -w "%{http_code}" \
      -X POST \
      -H "Content-Type: application/fhir+json" \
      -H "Accept: application/fhir+json" \
      --data-binary "@$file" \
      "${BASE_URL}/${resource_type}" 2>/dev/null)
  fi

  if [[ "$http_status" =~ ^2 ]]; then
    echo -e "  ${GREEN}OK${NC}    $resource_type/${resource_id:-<new>} (HTTP $http_status)"
    pass=$((pass + 1))
  else
    echo -e "  ${RED}FAIL${NC}  $resource_type/${resource_id:-<new>} (HTTP $http_status) — $(basename "$file")"
    fail=$((fail + 1))
  fi
}

echo ""
echo "PreLab FHIR Server — Load AU Profiles"
echo "Base URL  : $BASE_URL"
echo "Cache dir : $WORK_DIR"
echo "========================================"

for pkg_name in "${!PACKAGES[@]}"; do
  pkg_url="${PACKAGES[$pkg_name]}"
  pkg_tgz="$WORK_DIR/${pkg_name}.tgz"
  pkg_dir="$WORK_DIR/${pkg_name}"

  echo ""
  echo "Package: $pkg_name"
  echo "  URL: $pkg_url"

  # Download if not cached
  if [[ ! -f "$pkg_tgz" ]]; then
    echo -e "  ${YELLOW}Downloading...${NC}"
    if ! curl -fsSL -o "$pkg_tgz" "$pkg_url"; then
      echo -e "  ${RED}FAIL${NC}  Could not download $pkg_url"
      fail=$((fail + 1))
      continue
    fi
    echo -e "  ${GREEN}Downloaded${NC}"
  else
    echo -e "  ${YELLOW}Using cached${NC} $pkg_tgz"
  fi

  # Extract
  mkdir -p "$pkg_dir"
  tar -xzf "$pkg_tgz" -C "$pkg_dir" --strip-components=1 2>/dev/null || \
    tar -xzf "$pkg_tgz" -C "$pkg_dir" 2>/dev/null || true

  # Find and upload all JSON conformance resources
  echo "  Uploading conformance resources..."
  while IFS= read -r -d '' json_file; do
    upload_resource "$json_file"
  done < <(find "$pkg_dir" -name "*.json" -not -name "package.json" -not -name ".index.json" -print0 2>/dev/null)
done

echo ""
echo "========================================"
echo -e "Results: ${GREEN}$pass uploaded${NC}, ${RED}$fail failed${NC}, ${YELLOW}$skip skipped${NC} (non-conformance)"
echo ""

[[ $fail -eq 0 ]]
