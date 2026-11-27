import { expect, test } from '@playwright/test';
import type { APIRequestContext } from '@playwright/test';

const API = process.env.E2E_API_URL || 'http://localhost:8080/api/v1';
const suffix = () => String(Date.now()).slice(-8);

test('contract → delivery → receipt → voucher business chain', async ({ request }) => {
  const login = await request.post(`${API}/auth/login`, {
    data: { userName: 'admin', password: 'Admin@123' }
  });
  const loginBody = await login.json();
  expect(loginBody.code).toBe('0000');
  const headers = { Authorization: `Bearer ${loginBody.data.token}` };

  async function ok(method: 'get' | 'post', url: string, data?: unknown) {
    const res = await request[method](`${API}${url}`, { headers, data });
    const body = await res.json();
    expect(body.code, `${method} ${url}: ${body.msg}`).toBe('0000');
    return body.data;
  }

  const tag = suffix();
  const customerId = await ok('post', '/crm/customers', { name: `链路客户_${tag}`, status: 1 });
  const productId = await ok('post', '/inventory/products', {
    name: `链路产品_${tag}`,
    unit: '袋',
    salePrice: 100,
    purchasePrice: 60,
    status: 1
  });
  const warehouseId = await ok('post', '/inventory/warehouses', {
    code: `E2E_${tag}`,
    name: `链路仓_${tag}`,
    status: 1
  });
  const stockInId = await ok('post', '/inventory/stock-ins', {
    warehouseId,
    items: [{ productId, quantity: 10 }]
  });
  await ok('post', `/inventory/stock-ins/${stockInId}/confirm`);

  const contractId = await ok('post', '/sales/contracts', {
    customerId,
    title: `链路合同_${tag}`,
    taxRate: 0,
    items: [
      {
        productId,
        productName: '链路产品',
        unit: '袋',
        quantity: 10,
        unitPrice: 100,
        costPrice: 60
      }
    ]
  });
  await ok('post', `/sales/contracts/${contractId}/submit`);
  await ok('post', `/sales/contracts/${contractId}/activate`);

  const contract = await ok('get', `/sales/contracts/${contractId}`);
  const contractItemId = contract.items[0].id;
  expect(contractItemId).toBeTruthy();

  const deliveryId = await ok('post', '/sales/deliveries', {
    contractId,
    warehouseId,
    items: [{ contractItemId, quantity: 10 }]
  });
  await ok('post', `/sales/deliveries/${deliveryId}/confirm`);

  const delivery = await ok('get', `/sales/deliveries/${deliveryId}`);
  expect(delivery.status).toBe('CONFIRMED');
  expect(Number(delivery.totalCost)).toBe(600);

  const plans = await ok('get', `/sales/contracts/${contractId}/payment-plans`);
  expect(plans.length).toBeGreaterThan(0);
  await ok('post', `/sales/payment-plans/${plans[0].id}/receive`, { amount: plans[0].amount });

  const receivedPlan = (await ok('get', `/sales/contracts/${contractId}/payment-plans`))[0];
  expect(Number(receivedPlan.receivedAmount)).toBeCloseTo(Number(receivedPlan.amount), 2);

  await ok('post', `/sales/contracts/${contractId}/complete`);
  const completed = await ok('get', `/sales/contracts/${contractId}`);
  expect(completed.status).toBe('COMPLETED');
  expect(Number(completed.deliveredCostAmount)).toBe(600);
  expect(Number(completed.actualGrossProfit)).toBe(400);

  const deliveryVouchers = await ok('get', '/finance/vouchers?current=1&size=10&sourceType=SALES_DELIVERY');
  expect(deliveryVouchers.records.length).toBeGreaterThan(0);

  const receiptVouchers = await ok('get', '/finance/vouchers?current=1&size=10&sourceType=SALES_RECEIPT');
  expect(receiptVouchers.records.length).toBeGreaterThan(0);

  const commission = await ok(
    'get',
    `/performance/commissions?current=1&size=10&keyword=${encodeURIComponent(completed.code)}`
  );
  expect(commission.records.length).toBeGreaterThan(0);
  expect(Number(commission.records[0].amount)).toBe(12);
});
