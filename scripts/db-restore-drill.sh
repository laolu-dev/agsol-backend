#!/usr/bin/env bash
# Restore drill: restores a dump from scripts/db-backup.sh into a new, throwaway database,
# prints what came back, then drops the database again. A backup only counts once it has
# been restored.
#
#   scripts/db-restore-drill.sh backups/agsol-20261107T020000Z.dump
#
# RESTORE_ADMIN_URL is a database the script can connect to and create databases from
# (default: the local Postgres). Use a local or scratch server, never production.
# For an encrypted dump (.age), set AGE_IDENTITY to the matching private key file.
# KEEP=1 leaves the restored database in place for a closer look.
set -euo pipefail

dump="${1:?Usage: db-restore-drill.sh <dump file>}"
admin_url="${RESTORE_ADMIN_URL:-postgresql://localhost:5432/postgres}"
db="agsol_restore_drill_$(date -u +%Y%m%d%H%M%S)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

if [[ "$dump" == *.age ]]; then
  : "${AGE_IDENTITY:?Set AGE_IDENTITY to the age private key file for this dump}"
  (umask 077; age --decrypt --identity "$AGE_IDENTITY" --output "$work/backup.dump" "$dump")
  dump="$work/backup.dump"
fi

# The same server, with the new database's name in place of the admin database
target_url="$(python3 -c 'import sys,urllib.parse as u; p=u.urlsplit(sys.argv[1]); print(u.urlunsplit(p._replace(path="/"+sys.argv[2])))' "$admin_url" "$db")"

psql "$admin_url" -v ON_ERROR_STOP=1 -q -c "CREATE DATABASE $db"
if [[ "${KEEP:-0}" != 1 ]]; then
  trap 'psql "$admin_url" -q -c "DROP DATABASE IF EXISTS $db" >/dev/null; rm -rf "$work"' EXIT
fi

# The dump creates the public schema itself
psql "$target_url" -v ON_ERROR_STOP=1 -q -c "DROP SCHEMA public"

started=$(date +%s)
pg_restore --dbname="$target_url" --no-owner --no-privileges --exit-on-error "$dump"
echo "Restored into $db in $(( $(date +%s) - started )) s"

echo
echo "Rows per table:"
psql "$target_url" -q -At -F $'\t' -c "
  SELECT 'farmer', count(*) FROM farmer
  UNION ALL SELECT 'farm', count(*) FROM farm
  UNION ALL SELECT 'farm_boundary_file', count(*) FROM farm_boundary_file
  UNION ALL SELECT 'verification_tokens', count(*) FROM verification_tokens
  UNION ALL SELECT 'otp_code', count(*) FROM otp_code"
echo
echo "Latest migration: $(psql "$target_url" -q -At -c "SELECT version || ' ' || description FROM flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1")"

if [[ "${KEEP:-0}" == 1 ]]; then
  echo "Kept: $target_url (drop it with: psql \"$admin_url\" -c 'DROP DATABASE $db')"
else
  echo "Dropping $db"
fi
