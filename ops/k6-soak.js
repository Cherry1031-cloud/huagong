import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const USER = __ENV.USER || 'admin';
const PASSWORD = __ENV.PASSWORD || 'Admin@123';
const TENANT = __ENV.TENANT || 'perf';
const VUS = Number(__ENV.VUS || 10);
const REPORT_VUS = Number(__ENV.REPORT_VUS || 2);
const RAMP = __ENV.RAMP || '60s';
const HOLD = __ENV.HOLD || '5m';

export const options = {
  scenarios: {
    browse: {
      executor: 'ramping-vus',
      startVUs: 1,
      stages: [
        { duration: RAMP, target: VUS },
        { duration: HOLD, target: VUS },
        { duration: '30s', target: 0 }
      ],
      gracefulRampDown: '15s',
      exec: 'browse'
    },
    reports: {
      executor: 'constant-vus',
      vus: REPORT_VUS,
      duration: HOLD,
      startTime: '30s',
      exec: 'reports'
    }
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{scenario:browse}': ['p(95)<1000'],
    'http_req_duration{scenario:reports}': ['p(95)<5000']
  }
};

export function setup() {
  const login = http.post(
    `${BASE}/api/v1/auth/login`,
    JSON.stringify({ userName: USER, password: PASSWORD, tenantCode: TENANT }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  if (login.status !== 200 || login.json('code') !== '0000') {
    throw new Error(`login failed: ${login.status} ${login.body}`);
  }
  return { token: login.json('data.token') };
}

export function browse(data) {
  const headers = { Authorization: `Bearer ${data.token}` };
  const paths = [
    '/api/v1/crm/customers?current=1&size=10',
    '/api/v1/sales/contracts?current=1&size=10',
    '/api/v1/inventory/stocks?current=1&size=10',
    '/api/v1/finance/ledger/trial-balance'
  ];
  for (const path of paths) {
    const res = http.get(`${BASE}${path}`, { headers });
    check(res, {
      [`${path} ok`]: r => r.status === 200 && r.json('code') === '0000'
    });
  }
  sleep(0.5);
}

export function reports(data) {
  const headers = { Authorization: `Bearer ${data.token}` };
  const to = new Date();
  const from = new Date(to.getFullYear() - 3, to.getMonth(), to.getDate());
  const iso = value => value.toISOString().slice(0, 10);
  const paths = [
    `/api/v1/finance/ledger/trial-balance?from=${iso(from)}&to=${iso(to)}`,
    `/api/v1/finance/ledger/income-statement?from=${iso(from)}&to=${iso(to)}`,
    `/api/v1/finance/ledger/balance-sheet?asOf=${iso(to)}`
  ];
  for (const path of paths) {
    const res = http.get(`${BASE}${path}`, { headers });
    check(res, {
      [`${path} ok`]: r => r.status === 200 && r.json('code') === '0000'
    });
  }
  sleep(2);
}
