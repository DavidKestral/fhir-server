#!/usr/bin/env python3
"""seed.py — Posts all FHIR resources from ../seed/ to the HAPI FHIR server.

Usage: python seed.py [BASE_URL]
Default BASE_URL: http://localhost:8090/fhir
"""

import glob
import json
import os
import sys
import time
import urllib.request
import urllib.error

BASE_URL = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8090/fhir"

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
SEED_DIR = os.path.normpath(os.path.join(SCRIPT_DIR, "..", "seed"))

# ANSI colours
GREEN = "\033[0;32m"
RED = "\033[0;31m"
NC = "\033[0m"

pass_count = 0
fail_count = 0


def post_resource(filepath: str) -> None:
    global pass_count, fail_count

    filename = os.path.basename(filepath)

    try:
        with open(filepath, "r", encoding="utf-8") as f:
            resource = json.load(f)
    except (json.JSONDecodeError, OSError):
        print(f"{RED}  SKIP{NC}  {filename} — could not read resourceType")
        fail_count += 1
        return

    resource_type = resource.get("resourceType", "")
    if not resource_type:
        print(f"{RED}  SKIP{NC}  {filename} — could not read resourceType")
        fail_count += 1
        return

    resource_id = resource.get("id", "")
    data = json.dumps(resource).encode("utf-8")

    # Use PUT (upsert) if resource has an id, otherwise POST
    if resource_id:
        url = f"{BASE_URL}/{resource_type}/{resource_id}"
        method = "PUT"
    else:
        url = f"{BASE_URL}/{resource_type}"
        method = "POST"

    req = urllib.request.Request(
        url,
        data=data,
        method=method,
        headers={
            "Content-Type": "application/fhir+json",
            "Accept": "application/fhir+json",
        },
    )

    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            status = resp.status
        print(f"{GREEN}  OK{NC}    {filename} -> {resource_type} (HTTP {status})")
        pass_count += 1
    except urllib.error.HTTPError as e:
        print(f"{RED}  FAIL{NC}  {filename} -> {resource_type} (HTTP {e.code})")
        fail_count += 1
    except urllib.error.URLError as e:
        print(f"{RED}  FAIL{NC}  {filename} -> {resource_type} (URL error: {e.reason})")
        fail_count += 1


def wait_for_server(max_attempts: int = 20, delay: float = 5.0) -> bool:
    print("Waiting for FHIR server...")
    for i in range(1, max_attempts + 1):
        try:
            req = urllib.request.Request(f"{BASE_URL}/metadata")
            with urllib.request.urlopen(req, timeout=5):
                pass
            print(f"{GREEN}Server is ready.{NC}")
            return True
        except (urllib.error.URLError, OSError):
            if i == max_attempts:
                print(f"{RED}Server did not become ready after {max_attempts} attempts. Aborting.{NC}")
                return False
            print(f"  Attempt {i}/{max_attempts} — retrying in {delay:.0f}s...")
            time.sleep(delay)
    return False


def main() -> int:
    print()
    print("PreLab FHIR Server — Seed Script")
    print(f"Base URL : {BASE_URL}")
    print(f"Seed dir : {SEED_DIR}")
    print("----------------------------------------")

    if not wait_for_server():
        return 1

    print()

    # Collect seed files
    all_files = sorted(glob.glob(os.path.join(SEED_DIR, "*.json")))

    # Post Organization first (other resources reference it)
    org_files = [f for f in all_files if os.path.basename(f).startswith("organization")]
    other_files = [f for f in all_files if not os.path.basename(f).startswith("organization")]

    for filepath in org_files + other_files:
        post_resource(filepath)

    print()
    print("----------------------------------------")
    print(f"Results: {GREEN}{pass_count} passed{NC}, {RED}{fail_count} failed{NC}")
    print()

    return 1 if fail_count > 0 else 0


if __name__ == "__main__":
    sys.exit(main())
