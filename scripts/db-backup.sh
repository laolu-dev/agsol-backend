#!/usr/bin/env bash
# Dumps the app's data (the public schema) to a compressed, restorable file.
#
#   BACKUP_DATABASE_URL='postgresql://postgres.<ref>:<password>@aws-0-<region>.pooler.supabase.com:5432/postgres?sslmode=require' \
#     scripts/db-backup.sh [output-dir]
#
# Use the Supabase *session* pooler (port 5432): pg_dump doesn't work through the
# transaction pooler (6543). pg_dump must be the same major version as the server or newer.
#
# The dump holds users' personal data (names, emails). It is written readable by you only.
# Set BACKUP_AGE_RECIPIENT to an age public key (https://age-encryption.org) to encrypt it,
# and keep it somewhere private. Check a dump with scripts/db-restore-drill.sh.
set -euo pipefail

: "${BACKUP_DATABASE_URL:?Set BACKUP_DATABASE_URL to the session pooler connection string}"
out_dir="${1:-backups}"
mkdir -p "$out_dir"
umask 077

stamp="$(date -u +%Y%m%dT%H%M%SZ)"
file="$out_dir/agsol-$stamp.dump"

# Custom format: compressed, and pg_restore can pick tables from it. No owners or grants,
# so it restores into any database.
pg_dump "$BACKUP_DATABASE_URL" --format=custom --schema=public --no-owner --no-privileges --file="$file"

if [[ -n "${BACKUP_AGE_RECIPIENT:-}" ]]; then
  age --recipient "$BACKUP_AGE_RECIPIENT" --output "$file.age" "$file"
  rm -f "$file"
  file="$file.age"
fi

echo "Backup written: $file ($(du -h "$file" | cut -f1))"
echo "sha256: $(shasum -a 256 "$file" | cut -d' ' -f1)"
