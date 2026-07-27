#!/usr/bin/env bash
set -euo pipefail

REPOSITORY_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$REPOSITORY_ROOT"

SOURCE_GLOBS=(
  --hidden
  --glob '!**/.git/**'
  --glob '!**/build/**'
  --glob '!captures/**'
  --glob '!tools/security/audit-secrets.sh'
)

PATTERNS=(
  '-----BEGIN [A-Z ]*PRIVATE KEY-----'
  '(AKIA|ASIA)[0-9A-Z]{16}'
  'AIza[0-9A-Za-z_-]{35}'
  'gh[pousr]_[0-9A-Za-z]{30,}'
  'github_pat_[0-9A-Za-z_]{40,}'
  'xox[baprs]-[0-9A-Za-z-]{20,}'
  'eyJ[0-9A-Za-z_-]{20,}\.[0-9A-Za-z_-]{20,}\.[0-9A-Za-z_-]{20,}'
)

FAILED=0
for PATTERN in "${PATTERNS[@]}"; do
  if rg --line-number --ignore-case "${SOURCE_GLOBS[@]}" -- "$PATTERN"; then
    FAILED=1
  fi
done

if rg --files "${SOURCE_GLOBS[@]}" \
  | rg '(^|/)(google-services\.json|[^/]+\.(jks|keystore|p12|pfx|pem|key))$'; then
  FAILED=1
fi

if ((FAILED)); then
  echo "Potential secret material found." >&2
  exit 1
fi

echo "Secrets audit passed."
