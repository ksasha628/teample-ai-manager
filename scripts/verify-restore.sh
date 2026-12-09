#!/usr/bin/env bash
set -euo pipefail
: "${RESTORE_DATABASE_URL:?Set an isolated restore database URL}"
: "${BACKUP_AGE_IDENTITY:?BACKUP_AGE_IDENTITY is required}"
: "${BACKUP_ARCHIVE:?BACKUP_ARCHIVE is required}"
if [[ "${RESTORE_TARGET_ISOLATED:-}" != "true" ]]; then
  echo 'Refusing restore: set RESTORE_TARGET_ISOLATED=true only for a disposable isolated database.' >&2
  exit 2
fi
host="$(python3 -c 'import os,urllib.parse; print(urllib.parse.urlparse(os.environ["RESTORE_DATABASE_URL"]).hostname or "")')"
if [[ "$host" =~ (prod|production|primary) ]]; then echo 'Refusing production-like restore target.' >&2; exit 2; fi
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
age -d -i "$BACKUP_AGE_IDENTITY" "$BACKUP_ARCHIVE" | tar -C "$tmp" -xzf -
pg_restore --clean --if-exists --no-owner --no-acl --exit-on-error --dbname "$RESTORE_DATABASE_URL" "$tmp/database.dump"
tar -tzf "$tmp/media.tar.gz" >/dev/null
echo 'Database restored to the isolated target; media archive integrity checked.'
