#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

BACKUP="${1:-}"
if [ -z "${BACKUP}" ] || [ ! -f "${BACKUP}" ]; then
  echo "Usage: ./restore-db.sh backups/db-YYYYmmdd-HHMMSS.sql.gz" >&2
  exit 1
fi
if [ ! -f .env.prod ]; then
  echo "deploy/.env.prod not found." >&2
  exit 1
fi
set -a
# shellcheck disable=SC1091
. ./.env.prod
set +a
: "${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD is required}"
DB="${MYSQL_DATABASE:-huagong_erp}"

read -r -p "This will overwrite database ${DB}. Type RESTORE to continue: " answer
if [ "${answer}" != "RESTORE" ]; then
  echo "Aborted."
  exit 1
fi

gunzip -c "${BACKUP}" | docker compose -f docker-compose.prod.yml --env-file .env.prod exec -T mysql \
  mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" "${DB}"
echo "Database restored from ${BACKUP}"
