#!/usr/bin/env bash
# Runs the Phase 3b auth-switch environment on the local machine:
#   - MySQL/Redis from deploy/docker-compose.auth-test.yml
#   - backend/identity/gateway jars as local processes
#   - tools/auth-switch-smoke.sh assertions
# Test-only credentials; never use in production.
#
# Usage: bash tools/run-auth-switch-local.sh
# Optional: MVN=/path/to/mvn SKIP_BUILD=1 bash tools/run-auth-switch-local.sh
set -euo pipefail
cd "$(dirname "$0")/.."

MVN="${MVN:-mvn}"
JWT_SECRET="auth-test-secret-at-least-32-bytes-long!!"
MFA_KEY="auth-test-mfa-key"
MYSQL_PASSWORD="auth_test_root"
DB_NAME="huagong_auth_test"
DB_URL="jdbc:mysql://127.0.0.1:13316/${DB_NAME}?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false"
TENANT_URL="jdbc:mysql://127.0.0.1:13316/%s?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false"
PIDS=()

cleanup() {
  for pid in "${PIDS[@]:-}"; do
    kill "$pid" 2>/dev/null || true
  done
  docker compose -f deploy/docker-compose.auth-test.yml down >/dev/null 2>&1 || true
}
trap cleanup EXIT

wait_ready() {
  curl -fsS --retry 90 --retry-delay 2 --retry-all-errors "$1" >/dev/null
}

echo "== infrastructure =="
docker compose -f deploy/docker-compose.auth-test.yml up -d --wait mysql redis

if [ "${SKIP_BUILD:-0}" != "1" ]; then
  echo "== build jars =="
  (cd backend && ./mvnw -q -DskipTests package)
  "$MVN" -q -f services/identity/pom.xml -DskipTests package
  "$MVN" -q -f services/gateway/pom.xml -DskipTests package
fi

echo "== backend =="
DB_URL="$DB_URL" DB_USERNAME=root DB_PASSWORD="$MYSQL_PASSWORD" \
  REDIS_HOST=127.0.0.1 REDIS_PORT=16379 \
  JWT_SECRET="$JWT_SECRET" MFA_SECRET_KEY="$MFA_KEY" \
  FLYWAY_ENABLED=true PAYMENT_CHANNEL=none SERVER_PORT=18081 \
  FILE_ROOT=/tmp/huagong-auth-files LOG_PATH=/tmp/huagong-auth-logs \
  nohup java -jar backend/target/erp-backend-0.0.1-SNAPSHOT.jar \
  > /tmp/huagong-auth-backend.log 2>&1 &
PIDS+=($!)
wait_ready http://127.0.0.1:18081/actuator/health/readiness

echo "== identity =="
DB_URL="$DB_URL" DB_USERNAME=root DB_PASSWORD="$MYSQL_PASSWORD" \
  TENANT_DB_URL_TEMPLATE="$TENANT_URL" TENANT_DB_USERNAME=root \
  TENANT_DB_PASSWORD="$MYSQL_PASSWORD" \
  REDIS_HOST=127.0.0.1 REDIS_PORT=16379 \
  JWT_SECRET="$JWT_SECRET" MFA_SECRET_KEY="$MFA_KEY" \
  IDENTITY_INTERNAL_TOKEN=auth-test-internal-token \
  IDENTITY_NATIVE_AUTH_ENABLED=true IDENTITY_AUTH_UPSTREAM=http://127.0.0.1:18081 \
  SERVER_PORT=18082 \
  nohup java -jar services/identity/target/huagong-identity-0.1.0-SNAPSHOT.jar \
  > /tmp/huagong-auth-identity.log 2>&1 &
PIDS+=($!)
wait_ready http://127.0.0.1:18082/actuator/health/readiness

echo "== gateways =="
GATEWAY_UPSTREAM=http://127.0.0.1:18081 GATEWAY_AUTH_NATIVE_ENABLED=true \
  IDENTITY_SERVICE_URI=http://127.0.0.1:18082 JWT_SECRET="$JWT_SECRET" SERVER_PORT=18080 \
  nohup java -jar services/gateway/target/huagong-gateway-0.1.0-SNAPSHOT.jar \
  > /tmp/huagong-auth-gateway.log 2>&1 &
PIDS+=($!)
GATEWAY_UPSTREAM=http://127.0.0.1:18081 GATEWAY_AUTH_NATIVE_ENABLED=false \
  JWT_SECRET="$JWT_SECRET" SERVER_PORT=18090 \
  nohup java -jar services/gateway/target/huagong-gateway-0.1.0-SNAPSHOT.jar \
  > /tmp/huagong-auth-gateway-legacy.log 2>&1 &
PIDS+=($!)
wait_ready http://127.0.0.1:18080/actuator/health/readiness
wait_ready http://127.0.0.1:18090/actuator/health/readiness

echo "== assertions =="
bash tools/auth-switch-smoke.sh
