#!/usr/bin/env bash
# Sends a synthetic alert through Alertmanager and verifies the webhook sink
# received it. Run from the repository root or ops/ directory.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
COMPOSE_FILE="$ROOT_DIR/deploy/docker-compose.monitoring.yml"
SINK_LOG_WINDOW="${SINK_LOG_WINDOW:-2m}"

docker compose -f "$COMPOSE_FILE" up -d alert-sink alertmanager

echo "waiting for Alertmanager..."
for _ in $(seq 1 60); do
  if curl -fsS http://localhost:9093/-/ready >/dev/null 2>&1; then
    break
  fi
  sleep 1
done
curl -fsS http://localhost:9093/-/ready >/dev/null

ALERT_NAME="HuagongDrill-$(date +%s)"
STARTED_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
PAYLOAD=$(cat <<JSON
[{
  "labels": {
    "alertname": "${ALERT_NAME}",
    "severity": "warning",
    "instance": "alert-drill"
  },
  "annotations": {
    "summary": "告警投递演练",
    "description": "由 ops/alert-drill.sh 触发，用于验证 Alertmanager 到 webhook 的链路。"
  },
  "startsAt": "${STARTED_AT}"
}]
JSON
)

curl -fsS -X POST http://localhost:9093/api/v2/alerts \
  -H 'Content-Type: application/json' \
  -d "$PAYLOAD" >/dev/null
echo "alert posted: $ALERT_NAME"

for _ in $(seq 1 60); do
  if docker compose -f "$COMPOSE_FILE" logs --no-color --since "$SINK_LOG_WINDOW" alert-sink 2>/dev/null \
      | grep -q "$ALERT_NAME"; then
    echo "PASS: webhook sink received $ALERT_NAME"
    exit 0
  fi
  sleep 1
done

echo "FAIL: webhook sink did not receive $ALERT_NAME within 60s" >&2
docker compose -f "$COMPOSE_FILE" logs --no-color --tail 50 alert-sink >&2 || true
exit 1
