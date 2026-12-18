#!/usr/bin/env bash
# Manage only this checkout's existing PostgreSQL cluster.
set -euo pipefail
umask 077
unset PGHOSTADDR PGSERVICE PGPASSWORD
root=$(cd "$(dirname "$0")/.." && pwd -P)
data="$root/.local/postgres/data"
logs="$root/.local/postgres/logs"
backups="$root/.local/backups"
port=15432
db=security_log_analyzer

if [[ ! -f "$data/PG_VERSION" ]]; then
  echo "No project cluster at $data. See README.md for setup." >&2
  exit 1
fi

case "${1:-}" in
  start)
    if pg_ctl -D "$data" status >/dev/null; then
      echo "Project PostgreSQL is already running."
      exit 0
    fi
    mkdir -p "$logs"
    pg_ctl -D "$data" -l "$logs/postgres.log" -w start
    ;;
  stop)
    pg_ctl -D "$data" -m fast -w stop
    ;;
  status)
    pg_ctl -D "$data" status
    ;;
  backup)
    # The private socket and peer authentication avoid passwords and TCP fallback.
    pg_ctl -D "$data" status >/dev/null
    mkdir -p "$backups"
    file=$(mktemp "$backups/$db-$(date +%Y%m%d-%H%M%S)-XXXXXX")
    trap 'rm -f "$file"' EXIT
    pg_dump -w -h "$data" -p "$port" -U "$(id -un)" -Fc -f "$file" "$db"
    pg_restore --exit-on-error -f /dev/null "$file"
    mv "$file" "$file.dump"
    echo "$file.dump"
    ;;
  *)
    echo "Usage: $0 {start|stop|status|backup}" >&2
    exit 2
    ;;
esac
