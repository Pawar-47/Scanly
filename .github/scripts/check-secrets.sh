#!/usr/bin/env bash
# Blocks commits that contain credentials: keystores, local.properties, .env files,
# and high-signal key patterns in tracked source.
set -euo pipefail

fail=0

while IFS= read -r f; do
  echo "Forbidden credential file is tracked: $f"
  fail=1
done < <(git ls-files | grep -Ei '\.(jks|keystore|p12|pfx)$|(^|/)local\.properties$|(^|/)\.env($|\.)' || true)

if git grep -nIE 'sk-[A-Za-z0-9]{20,}|AIza[0-9A-Za-z_-]{30,}|-----BEGIN [A-Z ]*PRIVATE KEY-----' -- \
     . ':!docs/**' ':!*.md' ':!.github/scripts/**' ; then
  echo "Possible hardcoded secret found in the tracked source above."
  fail=1
fi

if [[ "$fail" -eq 0 ]]; then
  echo "No credentials or hardcoded keys found."
fi

exit "$fail"
