#!/usr/bin/env bash
# Phase 3b auth cutover smoke test.
#
# Expects the environment from deploy/docker-compose.auth-test.yml:
#   gateway-auth   http://127.0.0.1:18080  (identity native auth enabled)
#   gateway-legacy http://127.0.0.1:18090  (flag off, old monolith path)
#
# Run: docker compose -f deploy/docker-compose.auth-test.yml up -d --build --wait
#      bash tools/auth-switch-smoke.sh
set -euo pipefail

AUTH_URL="${AUTH_URL:-http://127.0.0.1:18080}"
LEGACY_URL="${LEGACY_URL:-http://127.0.0.1:18090}"
USERNAME="${ADMIN_USERNAME:-admin}"
PASSWORD="${ADMIN_PASSWORD:-Admin@123}"
PASS_COUNT=0

pass() { PASS_COUNT=$((PASS_COUNT + 1)); echo "PASS $*"; }
fail() { echo "FAIL $*" >&2; exit 1; }
assert_code() {
  local body=$1 expected=$2 label=$3
  local code
  code=$(jget "$body" code)
  [ "$code" = "$expected" ] || fail "$label: expected code $expected, got $code ($body)"
  pass "$label"
}

jget() {
  python - "$1" "$2" <<'PY'
import json, sys
value = json.loads(sys.argv[1])
for part in sys.argv[2].split("."):
    if part == "":
        continue
    if isinstance(value, list):
        value = value[int(part)]
    else:
        value = value[part]
if isinstance(value, (dict, list)):
    print(json.dumps(value))
elif isinstance(value, bool):
    print("true" if value else "false")
elif value is None:
    print("")
else:
    print(value)
PY
}

jlen() {
  python - "$1" "$2" <<'PY'
import json, sys
value = json.loads(sys.argv[1])
for part in sys.argv[2].split("."):
    if part:
        value = value[part]
print(len(value))
PY
}

post_json() {
  local url=$1 body=$2 token=${3:-}
  if [ -n "$token" ]; then
    curl -sS -X POST "$url" -H 'Content-Type: application/json' \
      -H "Authorization: Bearer $token" -d "$body"
  else
    curl -sS -X POST "$url" -H 'Content-Type: application/json' -d "$body"
  fi
}

get_json() {
  local url=$1 token=$2
  curl -sS "$url" -H "Authorization: Bearer $token"
}

totp() {
  python - "$1" <<'PY'
import base64, hashlib, hmac, struct, sys, time
secret = sys.argv[1].strip().upper()
pad = (-len(secret)) % 8
key = base64.b32decode(secret + "=" * pad)
counter = int(time.time()) // 30
digest = hmac.new(key, struct.pack(">Q", counter), hashlib.sha1).digest()
offset = digest[-1] & 0x0F
code = (struct.unpack(">I", digest[offset:offset + 4])[0] & 0x7FFFFFFF) % 1_000_000
print(f"{code:06d}")
PY
}

echo "== health =="
curl -fsS "$AUTH_URL/actuator/health/readiness" >/dev/null || fail "gateway-auth not ready"
curl -fsS "$LEGACY_URL/actuator/health/readiness" >/dev/null || fail "gateway-legacy not ready"
pass "both gateways ready"

echo "== native login through identity =="
LOGIN=$(post_json "$AUTH_URL/api/v1/auth/login" \
  "{\"userName\":\"$USERNAME\",\"password\":\"$PASSWORD\"}")
assert_code "$LOGIN" "0000" "native login"
TOKEN=$(jget "$LOGIN" data.token)
REFRESH=$(jget "$LOGIN" data.refreshToken)
[ -n "$TOKEN" ] && [ -n "$REFRESH" ] || fail "login returned empty tokens"

echo "== facade fallback to monolith =="
INFO=$(get_json "$AUTH_URL/api/v1/auth/getUserInfo" "$TOKEN")
assert_code "$INFO" "0000" "getUserInfo proxied by identity facade"
[ "$(jget "$INFO" data.userName)" = "$USERNAME" ] || fail "getUserInfo returned wrong user"
pass "facade returns the expected user"

echo "== refresh rotation =="
REFRESH1=$(post_json "$AUTH_URL/api/v1/auth/refreshToken" "{\"refreshToken\":\"$REFRESH\"}")
assert_code "$REFRESH1" "0000" "refresh"
NEW_REFRESH=$(jget "$REFRESH1" data.refreshToken)
REUSE=$(post_json "$AUTH_URL/api/v1/auth/refreshToken" "{\"refreshToken\":\"$REFRESH\"}")
assert_code "$REUSE" "8888" "old refresh token rejected after rotation"
REFRESH="$NEW_REFRESH"
TOKEN=$(jget "$REFRESH1" data.token)

echo "== logout revokes both tokens =="
LOGOUT=$(post_json "$AUTH_URL/api/v1/auth/logout" "{\"refreshToken\":\"$REFRESH\"}" "$TOKEN")
assert_code "$LOGOUT" "0000" "logout"
AFTER_LOGOUT=$(post_json "$AUTH_URL/api/v1/auth/refreshToken" "{\"refreshToken\":\"$REFRESH\"}")
assert_code "$AFTER_LOGOUT" "8888" "refresh rejected after logout"

echo "== MFA setup through facade, login verification through identity =="
LOGIN=$(post_json "$AUTH_URL/api/v1/auth/login" \
  "{\"userName\":\"$USERNAME\",\"password\":\"$PASSWORD\"}")
assert_code "$LOGIN" "0000" "login before MFA setup"
TOKEN=$(jget "$LOGIN" data.token)

SETUP=$(post_json "$AUTH_URL/api/v1/auth/mfa/setup" "{}" "$TOKEN")
assert_code "$SETUP" "0000" "MFA setup via facade"
SECRET=$(jget "$SETUP" data.secret)
[ -n "$SECRET" ] || fail "MFA setup returned no secret"
CODE=$(totp "$SECRET")
ENABLE=$(post_json "$AUTH_URL/api/v1/auth/mfa/enable" \
  "{\"password\":\"$PASSWORD\",\"code\":\"$CODE\"}" "$TOKEN")
assert_code "$ENABLE" "0000" "MFA enable via facade"
[ "$(jlen "$ENABLE" data.codes)" = "10" ] || fail "MFA enable did not return 10 recovery codes"
pass "MFA enrollment returned 10 recovery codes"

CHALLENGE=$(post_json "$AUTH_URL/api/v1/auth/login" \
  "{\"userName\":\"$USERNAME\",\"password\":\"$PASSWORD\"}")
assert_code "$CHALLENGE" "0000" "MFA login challenge"
[ "$(jget "$CHALLENGE" data.mfaRequired)" = "true" ] || fail "expected mfaRequired=true"
MFA_TOKEN=$(jget "$CHALLENGE" data.mfaToken)
[ -n "$MFA_TOKEN" ] || fail "MFA challenge token missing"

CODE=$(totp "$SECRET")
VERIFIED=$(post_json "$AUTH_URL/api/v1/auth/mfa/verify" \
  "{\"mfaToken\":\"$MFA_TOKEN\",\"code\":\"$CODE\"}")
assert_code "$VERIFIED" "0000" "MFA verify"
TOKEN=$(jget "$VERIFIED" data.token)
REFRESH=$(jget "$VERIFIED" data.refreshToken)

echo "== disable MFA before rollback check =="
CODE=$(totp "$SECRET")
DISABLE=$(post_json "$AUTH_URL/api/v1/auth/mfa/disable" \
  "{\"password\":\"$PASSWORD\",\"code\":\"$CODE\"}" "$TOKEN")
assert_code "$DISABLE" "0000" "MFA disable via facade"

echo "== switch rollback: legacy gateway bypasses identity =="
LEGACY_LOGIN=$(post_json "$LEGACY_URL/api/v1/auth/login" \
  "{\"userName\":\"$USERNAME\",\"password\":\"$PASSWORD\"}")
assert_code "$LEGACY_LOGIN" "0000" "monolith login with auth-native switch off"
LEGACY_TOKEN=$(jget "$LEGACY_LOGIN" data.token)
LEGACY_INFO=$(get_json "$LEGACY_URL/api/v1/auth/getUserInfo" "$LEGACY_TOKEN")
assert_code "$LEGACY_INFO" "0000" "monolith getUserInfo with switch off"

echo
echo "All auth switch checks passed ($PASS_COUNT assertions)."
