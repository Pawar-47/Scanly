#!/usr/bin/env bash
# Model integrity gate.
#
# A bundled model is a binary nobody reviews line by line, so the build checks it instead: presence,
# size ceiling, a digest that pins the exact bytes, and a manifest that declares version, tensors,
# normalisation and licence. With no model present the check passes with an explicit notice, because
# the app is designed to work without one and a classical-only build is a valid build.
#
# Digest: SHA-256 is verified whenever the manifest declares one. Until it is pinned, the git blob SHA
# is verified instead — the same bytes, pinned by a content hash — and this script prints the SHA-256
# of every model so it can be pinned on the next run.
set -euo pipefail

dir="app/src/main/assets/models"
manifest="$dir/manifest.json"

if [[ ! -d "$dir" ]]; then
  echo "No model directory: this build is classical-only and must work without a model."
  exit 0
fi

declare -a models=()
while IFS= read -r file; do
  [[ -n "$file" ]] && models+=("$file")
done < <(find "$dir" -maxdepth 1 -type f \( -name '*.tflite' -o -name '*.onnx' \) | sort)

if [[ ${#models[@]} -eq 0 ]]; then
  echo "No model bundled: this build is classical-only and must work without a model."
  exit 0
fi

if [[ ! -f "$manifest" ]]; then
  echo "MISSING: $manifest"
  echo "Every bundled model needs a digest, size ceiling, version, input/output schema and licence."
  exit 1
fi

python3 - "$dir" <<'PY'
import hashlib
import json
import os
import subprocess
import sys

root = sys.argv[1]
manifest_path = os.path.join(root, "manifest.json")

with open(manifest_path, encoding="utf-8") as handle:
    manifest = json.load(handle)

entries = manifest.get("models")
if not isinstance(entries, list) or not entries:
    print("MISSING: manifest.json declares no models")
    sys.exit(1)

required = ("file", "size_bytes", "version", "input", "output", "license")
declared = set()
failures = 0

for entry in entries:
    name = entry.get("file")
    if not name:
        print("MISSING: an entry has no file")
        failures += 1
        continue
    declared.add(name)

    for field in required:
        if not entry.get(field):
            print(f"MISSING: {name} does not declare {field}")
            failures += 1

    path = os.path.join(root, name)
    if not os.path.isfile(path):
        print(f"MISSING: {name} is declared but absent")
        failures += 1
        continue

    size = os.path.getsize(path)
    ceiling = entry.get("size_bytes")
    if isinstance(ceiling, int) and size > ceiling:
        print(f"TOO LARGE: {name} is {size} bytes, declared ceiling {ceiling}")
        failures += 1

    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    sha256 = digest.hexdigest()

    expected_sha = str(entry.get("sha256") or "").lower()
    expected_blob = str(entry.get("git_blob_sha") or "").lower()

    if expected_sha:
        if sha256 != expected_sha:
            print(f"DIGEST: {name} sha256 {sha256} does not match {expected_sha}")
            failures += 1
    elif expected_blob:
        blob = ""
        try:
            blob = subprocess.run(
                ["git", "hash-object", path],
                check=True, capture_output=True, text=True,
            ).stdout.strip().lower()
        except Exception as error:  # noqa: BLE001 - reported, not raised
            print(f"DIGEST: {name} git blob sha could not be computed: {error}")
            failures += 1
        if blob and blob != expected_blob:
            print(f"DIGEST: {name} git blob sha {blob} does not match {expected_blob}")
            failures += 1
        elif blob:
            print(f"NOTE: {name} is pinned by git blob sha; pin sha256={sha256} to make it explicit.")
    else:
        print(f"MISSING: {name} declares neither sha256 nor git_blob_sha")
        failures += 1

    print(f"OK: {name} {size} bytes sha256={sha256} version {entry.get('version')}")

bundled = {
    name
    for name in os.listdir(root)
    if name.endswith(".tflite") or name.endswith(".onnx")
}
for extra in sorted(bundled - declared):
    print(f"UNDECLARED: {extra} is bundled but absent from manifest.json")
    failures += 1

if failures:
    sys.exit(1)

print(f"Model artifacts verified: {len(entries)} declared, {len(bundled)} bundled.")
PY
