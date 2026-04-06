#!/usr/bin/env python3
"""load-au-profiles.py — Downloads AU Core and AU eRequesting StructureDefinitions
                         and uploads them to the HAPI FHIR server.

Usage: python load-au-profiles.py [BASE_URL]
Default BASE_URL: http://localhost:8090/fhir
"""

import json
import os
import sys
import tarfile
import urllib.request
import urllib.error

BASE_URL = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8090/fhir"

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
CACHE_DIR = os.path.normpath(os.path.join(SCRIPT_DIR, "..", ".au-profiles-cache"))

PACKAGES = {
    "au-core": "https://hl7.org.au/fhir/core/1.0.0/package.tgz",
    "au-ereq": "https://hl7.org.au/fhir/ereq/1.0.0/package.tgz",
}

CONFORMANCE_TYPES = {
    "StructureDefinition",
    "ValueSet",
    "CodeSystem",
    "SearchParameter",
    "OperationDefinition",
    "CapabilityStatement",
    "NamingSystem",
}

# ANSI colours
GREEN = "\033[0;32m"
RED = "\033[0;31m"
YELLOW = "\033[1;33m"
NC = "\033[0m"

pass_count = 0
fail_count = 0
skip_count = 0


def upload_resource(filepath: str) -> None:
    global pass_count, fail_count, skip_count

    try:
        with open(filepath, "r", encoding="utf-8") as f:
            resource = json.load(f)
    except (json.JSONDecodeError, OSError):
        skip_count += 1
        return

    resource_type = resource.get("resourceType", "")
    if resource_type not in CONFORMANCE_TYPES:
        skip_count += 1
        return

    resource_id = resource.get("id", "")
    data = json.dumps(resource).encode("utf-8")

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

    display_id = resource_id or "<new>"
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            status = resp.status
        print(f"  {GREEN}OK{NC}    {resource_type}/{display_id} (HTTP {status})")
        pass_count += 1
    except urllib.error.HTTPError as e:
        print(
            f"  {RED}FAIL{NC}  {resource_type}/{display_id} (HTTP {e.code}) — {os.path.basename(filepath)}"
        )
        fail_count += 1
    except urllib.error.URLError as e:
        print(
            f"  {RED}FAIL{NC}  {resource_type}/{display_id} (URL error: {e.reason}) — {os.path.basename(filepath)}"
        )
        fail_count += 1


def download_package(name: str, url: str) -> str | None:
    """Download a package.tgz, returning the extraction directory or None on failure."""
    tgz_path = os.path.join(CACHE_DIR, f"{name}.tgz")
    extract_dir = os.path.join(CACHE_DIR, name)

    print(f"\nPackage: {name}")
    print(f"  URL: {url}")

    # Download if not cached
    if not os.path.isfile(tgz_path):
        print(f"  {YELLOW}Downloading...{NC}")
        try:
            urllib.request.urlretrieve(url, tgz_path)
            print(f"  {GREEN}Downloaded{NC}")
        except (urllib.error.URLError, OSError) as e:
            print(f"  {RED}FAIL{NC}  Could not download {url} — {e}")
            # Remove partial download
            if os.path.isfile(tgz_path):
                os.remove(tgz_path)
            return None
    else:
        print(f"  {YELLOW}Using cached{NC} {tgz_path}")

    # Extract
    os.makedirs(extract_dir, exist_ok=True)
    try:
        with tarfile.open(tgz_path, "r:gz") as tar:
            tar.extractall(extract_dir, filter="data")
    except (tarfile.TarError, OSError) as e:
        print(f"  {RED}FAIL{NC}  Could not extract {tgz_path} — {e}")
        return None

    return extract_dir


def find_json_files(directory: str) -> list[str]:
    """Walk a directory and return paths to all JSON files, excluding package metadata."""
    skip_names = {"package.json", ".index.json"}
    result = []
    for root, _dirs, files in os.walk(directory):
        for fname in sorted(files):
            if fname.endswith(".json") and fname not in skip_names:
                result.append(os.path.join(root, fname))
    return result


def main() -> int:
    global fail_count

    os.makedirs(CACHE_DIR, exist_ok=True)

    print()
    print("PreLab FHIR Server — Load AU Profiles")
    print(f"Base URL  : {BASE_URL}")
    print(f"Cache dir : {CACHE_DIR}")
    print("========================================")

    for pkg_name, pkg_url in PACKAGES.items():
        extract_dir = download_package(pkg_name, pkg_url)
        if extract_dir is None:
            fail_count += 1
            continue

        print("  Uploading conformance resources...")
        for json_path in find_json_files(extract_dir):
            upload_resource(json_path)

    print()
    print("========================================")
    print(
        f"Results: {GREEN}{pass_count} uploaded{NC}, "
        f"{RED}{fail_count} failed{NC}, "
        f"{YELLOW}{skip_count} skipped{NC} (non-conformance)"
    )
    print()

    return 1 if fail_count > 0 else 0


if __name__ == "__main__":
    sys.exit(main())
