#!/usr/bin/env bash
# Initialise a fresh E2E database. Approval runs its shared-schema migration
# separately, so create its callback outbox before loading the seed.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
COMPOSE=(docker compose -p huagong-auth-test -f "$ROOT/deploy/docker-compose.auth-test.yml")

for migration in "$ROOT"/services/approval/src/main/resources/db/migration/V*.sql; do
  "${COMPOSE[@]}" exec -T mysql mysql -uroot -pauth_test_root huagong_auth_test \
    < "$migration"
done

"${COMPOSE[@]}" exec -T mysql mysql --default-character-set=utf8mb4 -uroot -pauth_test_root \
  huagong_auth_test < "$ROOT/deploy/session-e2e/seed.sql"

echo "E2E database initialised"
