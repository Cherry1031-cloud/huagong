import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 10,
  duration: '30s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<1500']
  }
};

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const USER = __ENV.USER || 'admin';
const PASSWORD = __ENV.PASSWORD || 'Admin@123';
const TENANT = __ENV.TENANT || 'default';

export default function () {
  const login = http.post(
    `${BASE}/api/v1/auth/login`,
    JSON.stringify({ userName: USER, password: PASSWORD, tenantCode: TENANT }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  check(login, {
    'login ok': r => r.status === 200 && r.json('code') === '0000'
  });
  if (login.status !== 200 || login.json('code') !== '0000') {
    sleep(1);
    return;
  }

  const headers = { Authorization: `Bearer ${login.json('data.token')}` };
  const paths = [
    '/api/v1/crm/customers?current=1&size=10',
    '/api/v1/sales/contracts?current=1&size=10',
    '/api/v1/finance/ledger/trial-balance',
    '/api/v1/finance/ledger/balance-sheet'
  ];
  for (const path of paths) {
    const res = http.get(`${BASE}${path}`, { headers });
    check(res, {
      [`${path} ok`]: r => r.status === 200 && r.json('code') === '0000'
    });
  }
  sleep(1);
}
