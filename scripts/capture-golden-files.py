#!/usr/bin/env python3
"""capture-golden-files.py — Capture normalized FHIR responses for golden-file comparison.

Sends a set of requests to a running FHIR server, normalizes the responses
(strips timestamps, version IDs, sorts Bundle entries), and saves them
to test/golden/ for diffing between HAPI and the custom server.

Usage: python capture-golden-files.py [BASE_URL]
Default BASE_URL: http://localhost:8090/fhir
"""

import json
import os
import sys
import urllib.request
import urllib.error

BASE_URL = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8090/fhir"

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
GOLDEN_DIR = os.path.normpath(os.path.join(SCRIPT_DIR, "..", "test", "golden"))

# Requests to capture
REQUESTS = [
    ("metadata.json", "/metadata"),
    ("organization-read.json", "/Organization/prelab-org"),
    ("patient-search-family.json", "/Patient?family=Smith"),
    ("patient-search-contains.json", "/Patient?family:contains=smi"),
    ("patient-search-identifier-ihi.json",
     "/Patient?identifier=http://ns.electronichealth.net.au/id/hi/ihi/1.0|8003608166690503"),
    ("patient-search-identifier-medicare.json",
     "/Patient?identifier=http://ns.electronichealth.net.au/id/medicare-number|2428778132"),
    ("practitioner-search-identifier.json",
     "/Practitioner?identifier=http://ns.electronichealth.net.au/id/medicare-provider-number|2426621B"),
    ("location-search-include.json",
     "/Location?status=active&_include=Location:organization"),
    ("activity-definition-search-code.json",
     "/ActivityDefinition?code=http://snomed.info/sct|26604007"),
]


def normalize(data):
    """Strip volatile fields so golden files can be compared across servers."""
    if isinstance(data, dict):
        # Remove volatile meta fields
        if "meta" in data:
            data["meta"].pop("lastUpdated", None)
            data["meta"].pop("versionId", None)
            if not data["meta"]:
                del data["meta"]

        # Normalize Bundle links (replace base URL with placeholder)
        if data.get("resourceType") == "Bundle":
            for link in data.get("link", []):
                if "url" in link:
                    link["url"] = link["url"].replace(BASE_URL, "BASE_URL")

            # Sort entries by fullUrl for consistent ordering
            entries = data.get("entry", [])
            entries.sort(key=lambda e: e.get("fullUrl", ""))

            # Remove Bundle-level meta and id
            data.pop("id", None)
            data.pop("meta", None)

        # Recurse
        for key, val in data.items():
            normalize(val)

    elif isinstance(data, list):
        for item in data:
            normalize(item)

    return data


def fetch(path):
    url = BASE_URL + path
    req = urllib.request.Request(url, headers={"Accept": "application/fhir+json"})
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        print(f"  ERROR: HTTP {e.code} for {path}")
        return None
    except urllib.error.URLError as e:
        print(f"  ERROR: {e.reason} for {path}")
        return None


def main():
    os.makedirs(GOLDEN_DIR, exist_ok=True)

    print()
    print("Golden File Capture")
    print(f"Base URL  : {BASE_URL}")
    print(f"Output dir: {GOLDEN_DIR}")
    print("----------------------------------------")

    captured = 0
    failed = 0

    for filename, path in REQUESTS:
        data = fetch(path)
        if data is None:
            failed += 1
            continue

        normalized = normalize(data)
        filepath = os.path.join(GOLDEN_DIR, filename)
        with open(filepath, "w", encoding="utf-8") as f:
            json.dump(normalized, f, indent=2, ensure_ascii=False)
        print(f"  OK  {filename}")
        captured += 1

    print()
    print(f"Captured: {captured}, Failed: {failed}")
    return 1 if failed > 0 else 0


if __name__ == "__main__":
    sys.exit(main())
