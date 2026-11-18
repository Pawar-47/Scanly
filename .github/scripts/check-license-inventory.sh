#!/usr/bin/env bash
# Fails when a declared dependency is not documented in docs/OPEN_SOURCE_RESOURCES.md.
# Keeping the inventory honest is the point: a new library cannot land undocumented.
set -euo pipefail

catalog="gradle/libs.versions.toml"
doc="docs/OPEN_SOURCE_RESOURCES.md"

if [[ ! -f "$catalog" ]]; then
  echo "Version catalog not found at $catalog"
  exit 1
fi

if [[ ! -f "$doc" ]]; then
  echo "Licence inventory not found at $doc"
  exit 1
fi

missing=0
while IFS= read -r coordinate; do
  if ! grep -qF "$coordinate" "$doc"; then
    echo "MISSING: $coordinate is declared in $catalog but absent from $doc"
    missing=1
  fi
done < <(grep -oE 'module = "[^"]+"' "$catalog" | sed -E 's/.*"([^"]+)".*/\1/' | sort -u)

if [[ "$missing" -ne 0 ]]; then
  echo
  echo "Licence inventory incomplete. Document each dependency, its licence and its purpose."
  exit 1
fi

echo "Licence inventory covers every declared dependency."
