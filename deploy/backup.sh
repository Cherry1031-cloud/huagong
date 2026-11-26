#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

if [ ! -f .env.prod ]; then
  echo "deploy/.env.prod not found. Copy .env.prod.example first." >&2
  exit 1
fi
set -a
# shellcheck disable=SC1091
. ./.env.prod
set +a

: "${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD is required}"
DB="${MYSQL_DATABASE:-huagong_erp}"
STAMP="$(date +%Y%m%d-%H%M%S)"
mkdir -p backups

echo "Backing up database ${DB}..."
docker compose -f docker-compose.prod.yml --env-file .env.prod exec -T mysql \
  mysqldump -uroot -p"${MYSQL_ROOT_PASSWORD}" --single-transaction --routines --triggers \
  --default-character-set=utf8mb4 "${DB}" | gzip > "backups/db-${STAMP}.sql.gz"

echo "Backing up uploaded files..."
docker compose -f docker-compose.prod.yml --env-file .env.prod exec -T backend \
  tar czf - -C /app/data files > "backups/files-${STAMP}.tar.gz"

echo "Cleaning backups older than 14 days..."
find backups -type f -mtime +14 -delete

echo "Backup completed: backups/db-${STAMP}.sql.gz, backups/files-${STAMP}.tar.gz"
