import http from 'k6/http';
import { check, sleep } from 'k6';

const BASES = (__ENV.BASE_URLS ||
  'http://host.docker.internal:8080,http://host.docker.internal:8081')
  .split(',')
  .map(value => value.trim())
  .filter(Boolean);
const USER = __ENV.USER || 'admin';
const PASSWORD = __ENV.PASSWORD || 'Admin@123';
const TENANT = __ENV.TENANT || 'perf';

export const options = {
  vus: Number(__ENV.VUS || 20),
  duration: __ENV.DURATION || '2m',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<1000']
  }
};

export function setup() {
  const login = http.post(
    `${BASES[0]}/api/v1/auth/login`,
    JSON.stringify({ userName: USER, password: PASSWORD, tenantCode: TENANT }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  if (login.status !== 200 || login.json('code') !== '0000') {
    throw new Error(`login failed: ${login.status} ${login.body}`);
  }
  return { token: login.json('data.token') };
}

export default function (data) {
  const base = BASES[(__VU + __ITER) % BASES.length];
  const headers = { Authorization: `Bearer ${data.token}` };
  const paths = [
    '/api/v1/crm/customers?current=1&size=10',
    '/api/v1/sales/contracts?current=1&size=10',
    '/api/v1/inventory/stocks?current=1&size=10',
    '/api/v1/finance/ledger/trial-balance'
  ];
  for (const path of paths) {
    const res = http.get(`${base}${path}`, { headers, tags: { instance: base } });
    check(res, {
      [`${base}${path} ok`]: r => r.status === 200 && r.json('code') === '0000'
    });
  }
  sleep(0.3);
}
