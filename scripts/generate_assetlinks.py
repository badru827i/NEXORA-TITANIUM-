#!/usr/bin/env python3
"""Generate Android Digital Asset Links for NEXORA's Firebase Hosting site.

Required environment variables:
  NEXORA_PACKAGE_NAME  Android application ID (defaults to this repository's ID)
  NEXORA_SHA256        SHA-256 signing-certificate fingerprint, colon-separated
                       or as 64 hexadecimal characters.

The fingerprint must belong to the exact APK installed on the test device.
"""
import json
import os
import re
from pathlib import Path

package_name = os.environ.get("NEXORA_PACKAGE_NAME", "com.nexora.titanium").strip()
fingerprint = os.environ.get("NEXORA_SHA256", "").strip().upper()

if not re.fullmatch(r"(?i)[A-Z0-9_]+(?:\.[A-Z0-9_]+)*", package_name):
    raise SystemExit("Invalid NEXORA_PACKAGE_NAME.")

normalized = re.sub(r"[^0-9A-F]", "", fingerprint)
if not re.fullmatch(r"[0-9A-F]{64}", normalized):
    raise SystemExit(
        "NEXORA_SHA256 must be the SHA-256 signing certificate fingerprint "
        "(64 hexadecimal characters, colons optional)."
    )

formatted = ":".join(normalized[i:i + 2] for i in range(0, 64, 2))
document = [
    {
        "relation": ["delegate_permission/common.handle_all_urls"],
        "target": {
            "namespace": "android_app",
            "package_name": package_name,
            "sha256_cert_fingerprints": [formatted],
        },
    }
]

output = Path("firebase-public/.well-known/assetlinks.json")
output.parent.mkdir(parents=True, exist_ok=True)
output.write_text(json.dumps(document, indent=2) + "\n", encoding="utf-8")
print(f"Generated {output} for {package_name}.")
print("Deploy this file only after confirming the fingerprint matches the installed APK.")
