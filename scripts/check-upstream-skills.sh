#!/usr/bin/env bash
# Checks two things about github.com/pedrambuilds/linkedin-agent-skill:
# 1. Is there a newer commit than the pinned one below?
# 2. Do the bundled skill files still match the pinned commit?
# Exit code 0 means: up to date and identical. Exit code 1 means: review needed.
set -u

UPSTREAM_REPO="${UPSTREAM_REPO:-pedrambuilds/linkedin-agent-skill}"
PINNED_COMMIT="${PINNED_COMMIT:-f919996da17c6243432e77fb22ade7cd1efa93d9}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CURL="${CURL:-curl}"
CURL_OPTS="${CURL_OPTS:-}"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

problems=0

echo "Upstream repo: $UPSTREAM_REPO"
echo "Pinned commit: $PINNED_COMMIT"

latest="$($CURL $CURL_OPTS -fsSL "https://api.github.com/repos/$UPSTREAM_REPO/commits/main" \
  | sed -n 's/^  "sha": "\([0-9a-f]\{40\}\)",.*/\1/p' | head -1)"
if [ -z "$latest" ]; then
  echo "Could not read the latest commit from GitHub (rate limit or network)." >&2
  exit 2
fi
if [ "$latest" != "$PINNED_COMMIT" ]; then
  echo "NEW UPSTREAM COMMIT: $latest"
  echo "  https://github.com/$UPSTREAM_REPO/compare/$PINNED_COMMIT...$latest"
  echo "  Review the diff, copy changed files, and update PINNED_COMMIT in this script and the README."
  problems=1
else
  echo "Upstream main is at the pinned commit."
fi

echo
echo "Downloading the pinned snapshot..."
snapshot_url="https://codeload.github.com/$UPSTREAM_REPO/tar.gz/$PINNED_COMMIT"
if ! $CURL $CURL_OPTS -fsSL "$snapshot_url" -o "$TMP/upstream.tar.gz"; then
  echo "Could not download $snapshot_url" >&2
  exit 2
fi
tar -xzf "$TMP/upstream.tar.gz" -C "$TMP"
SRC="$TMP/$(basename "$UPSTREAM_REPO")-$PINNED_COMMIT"

compare_file() {
  local upstream="$1" local_file="$2"
  if [ ! -f "$upstream" ]; then
    echo "MISSING IN UPSTREAM: ${upstream#"$SRC"/}"
    problems=1
    return
  fi
  if [ ! -f "$local_file" ]; then
    echo "MISSING LOCALLY: ${local_file#"$ROOT"/}"
    problems=1
    return
  fi
  if ! diff -q "$upstream" "$local_file" >/dev/null; then
    echo "DIFFERS: ${local_file#"$ROOT"/}  (upstream: ${upstream#"$SRC"/})"
    diff -u "$upstream" "$local_file" | head -20
    problems=1
  fi
}

echo "Comparing bundled files with upstream..."
for dir in "$SRC"/skills/li-*; do
  name="$(basename "$dir")"
  for file in "$dir"/*; do
    base="$(basename "$file")"
    case "$name/$base" in
      li-human/humanizer.py|li-human/words.json|li-post/hooks.json|li-profile/rubric.json) continue ;;
    esac
    compare_file "$file" "$ROOT/app/src/main/resources/skills/$name/$base"
  done
done
compare_file "$SRC/skills/li-post/hooks.json" "$ROOT/app/src/main/resources/repo/hooks.json"
compare_file "$SRC/skills/li-profile/rubric.json" "$ROOT/app/src/main/resources/repo/rubric.json"
compare_file "$SRC/skills/li-human/words.json" "$ROOT/app/src/main/resources/repo/words.json"

if [ "$problems" -eq 0 ]; then
  echo "All bundled skill files match the pinned commit."
else
  echo
  echo "Sync check found differences. Update the files or the pinned commit, then run this script again."
fi
exit "$problems"
