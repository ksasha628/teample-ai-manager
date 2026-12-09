#!/usr/bin/env bash
set -euo pipefail
: "${DATABASE_URL:?DATABASE_URL is required}"
: "${MEDIA_ROOT:?MEDIA_ROOT is required}"
: "${BACKUP_AGE_RECIPIENT:?BACKUP_AGE_RECIPIENT is required}"
command -v pg_dump >/dev/null
command -v age >/dev/null
command -v tar >/dev/null
stamp="$(date -u +%Y%m%dT%H%M%SZ)"
out="${BACKUP_DIR:-./backups}"
mkdir -p "$out"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
pg_dump --format=custom --no-owner --no-acl "$DATABASE_URL" > "$tmp/database.dump"
tar -C "$(dirname "$MEDIA_ROOT")" -czf "$tmp/media.tar.gz" "$(basename "$MEDIA_ROOT")"
tar -C "$tmp" -czf - database.dump media.tar.gz | age -r "$BACKUP_AGE_RECIPIENT" > "$out/teample-$stamp.tar.gz.age"
sha256sum "$out/teample-$stamp.tar.gz.age" > "$out/teample-$stamp.tar.gz.age.sha256"
