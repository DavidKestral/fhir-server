#!/usr/bin/env python3
"""health-check.py — Verifies the HAPI FHIR server is running and reports its FHIR version.

Usage: python health-check.py [BASE_URL]
Default BASE_URL: http://localhost:8090/fhir
"""

import json
import sys
import urllib.request
import urllib.error

BASE_URL = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8090/fhir"

# ANSI colours
GREEN = "\033[0;32m"
RED = "\033[0;31m"
NC = "\033[0m"


def main() -> int:
    print()
    print("PreLab FHIR Server — Health Check")
    print(f"Base URL: {BASE_URL}")
    print("----------------------------------------")

    # Fetch CapabilityStatement
    req = urllib.request.Request(
        f"{BASE_URL}/metadata",
        headers={"Accept": "application/fhir+json"},
    )

    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            data = json.loads(resp.read().decode("utf-8"))
    except (urllib.error.URLError, OSError) as e:
        print(f"{RED}FAIL{NC}  Could not reach {BASE_URL}/metadata")
        print("      Is the server running? Try: docker compose up -d")
        return 1

    fhir_version = data.get("fhirVersion", "unknown")
    software = data.get("software", {})
    software_name = software.get("name", "unknown")
    software_version = software.get("version", "unknown")
    resource_count = sum(
        len(rest.get("resource", []))
        for rest in data.get("rest", [])
    )

    print(f"{GREEN}OK{NC}    Server is up")
    print(f"      Software     : {software_name} {software_version}")
    print(f"      FHIR version : {fhir_version}")
    print(f"      Resources    : {resource_count} resource types supported")
    print()

    # Quick sanity — confirm R4
    if fhir_version == "4.0.1":
        print(f"{GREEN}PASS{NC}  FHIR R4 (4.0.1) confirmed")
    else:
        print(f"{RED}WARN{NC}  Expected FHIR 4.0.1, got: {fhir_version}")

    print()
    return 0


if __name__ == "__main__":
    sys.exit(main())
