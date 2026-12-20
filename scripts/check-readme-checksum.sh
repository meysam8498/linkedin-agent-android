#!/usr/bin/env bash
# Checks that the SHA-256 of a release APK matches the value in README.md.
# Usage: scripts/check-readme-checksum.sh <apk> [README.md]
set -euo pipefail

apk="${1:?usage: check-readme-checksum.sh <apk> [README.md]}"
readme="${2:-README.md}"

if [[ ! -f "$apk" ]]; then
  echo "APK not found: $apk" >&2
  exit 1
fi
if [[ ! -f "$readme" ]]; then
  echo "README not found: $readme" >&2
  exit 1
fi

actual="$(sha256sum "$apk" | awk '{print $1}')"
expected="$(grep -oE 'SHA-256 \(v[0-9.]+\): `[0-9a-f]{64}`' "$readme" | head -1 | grep -oE '[0-9a-f]{64}' || true)"

if [[ -z "$expected" ]]; then
  echo "No release SHA-256 found in $readme" >&2
  exit 1
fi

if [[ "$actual" != "$expected" ]]; then
  echo "Checksum mismatch." >&2
  echo "APK:    $actual" >&2
  echo "README: $expected" >&2
  exit 1
fi
echo "Checksum matches README: $actual"
