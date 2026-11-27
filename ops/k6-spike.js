import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const USER = __ENV.USER || 'admin';
const PASSWORD = __ENV.PASSWORD || 'Admin@123';
const TENANT = __ENV.TENANT || 'perf';
const VUS = Number(__ENV.VUS || 40);

export const options = {
  scenarios: {
    spike: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: __ENV.RAMP || '10s', target: VUS },
        { duration: __ENV.HOLD || '60s', target: VUS },
        { duration: '10s', target: 0 }
      ],
      gracefulRampDown: '5s'
    }
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<1500']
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

export default function (data) {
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
  sleep(0.3);
}
