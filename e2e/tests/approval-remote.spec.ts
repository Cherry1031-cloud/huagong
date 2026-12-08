import { expect, test } from '@playwright/test';
import type { APIRequestContext, Page } from '@playwright/test';

/**
 * Full remote approval chain: backend-remote starts an instance through the
 * approval service, the approval center decides it, and the persisted callback
 * drives the purchase order to CONFIRMED.
 */
const enabled = process.env.E2E_APPROVAL_REMOTE === '1';
const baseURL = process.env.E2E_APPROVAL_BASE_URL || 'http://127.0.0.1:19528';
const apiURL = process.env.E2E_APPROVAL_API_URL || 'http://127.0.0.1:18083/api/v1';

test.skip(!enabled, 'set E2E_APPROVAL_REMOTE=1 with the approval-remote stack running');
test.use({ baseURL });

const tenantUser = {
  userName: process.env.E2E_TENANT_USER || 'tenant_admin',
  password: process.env.E2E_TENANT_PASSWORD || 'Admin@123',
  tenantCode: process.env.E2E_TENANT_CODE || 'tenant2'
};

async function loginViaUi(page: Page) {
  await page.goto('/login');
  await page.evaluate(() => localStorage.clear());
  await page.reload();
  await page.getByPlaceholder('请输入用户名').fill(tenantUser.userName);
  await page.getByPlaceholder('请输入密码').fill(tenantUser.password);
  await page.getByPlaceholder('租户编码（默认 default）').fill(tenantUser.tenantCode);
  await page.getByRole('button', { name: '确认' }).click();
  await expect(page).toHaveURL(/\/home/, { timeout: 20_000 });
}

async function authHeader(page: Page) {
  const token = await page.evaluate(() => {
    const raw = localStorage.getItem('SOY_token') || localStorage.getItem('token');
    return raw ? JSON.parse(raw) : null;
  });
  return { Authorization: `Bearer ${token}` };
}

async function createId(
  request: APIRequestContext,
  headers: Record<string, string>,
  path: string,
  data: Record<string, unknown>
) {
  const response = await request.post(`${apiURL}${path}`, { headers, data });
  expect(response.status(), await response.text()).toBe(200);
  const body = await response.json();
  expect(body.code).toBe('0000');
  return body.data as string;
}

test('remote start, approval and callback confirm the purchase order', async ({ page }) => {
  const stamp = Date.now();
  const flowName = `E2E远程审批${String(stamp).slice(-6)}`;
  await loginViaUi(page);
  const headers = await authHeader(page);

  const flow = await page.request.post(`${apiURL}/approval-flows`, {
    headers,
    data: {
      bizType: 'PURCHASE_ORDER',
      name: flowName,
      minAmount: 0,
      enabled: 1,
      steps: [{ roleCode: 'R_SALES', approvalMode: 'ANY', conditionOperator: 'ALWAYS' }]
    }
  });
  expect(flow.status(), await flow.text()).toBe(200);
  const flowBody = await flow.json();
  expect(flowBody.code).toBe('0000');

  const supplierId = await createId(page.request, headers, '/purchase/suppliers', {
    name: `E2E远程供应商${stamp}`,
    status: 1
  });
  const productId = await createId(page.request, headers, '/inventory/products', {
    name: `E2E远程产品${stamp}`,
    unit: '个',
    purchasePrice: 10,
    salePrice: 20,
    status: 1
  });
  const orderId = await createId(page.request, headers, '/purchase/orders', {
    supplierId,
    items: [{ productId, quantity: 2, unitPrice: 10 }]
  });

  const confirmed = await page.request.post(`${apiURL}/purchase/orders/${orderId}/confirm`, {
    headers,
    data: {}
  });
  expect(confirmed.status(), await confirmed.text()).toBe(200);
  expect((await confirmed.json()).code).toBe('0000');

  const pending = await page.request.get(`${apiURL}/purchase/orders/${orderId}`, { headers });
  const order = (await pending.json()).data;
  expect(order.status).toBe('PENDING_APPROVAL');
  const orderCode = order.code;

  await page.goto('/approval/center');
  const row = page
    .locator('.n-data-table-tbody .n-data-table-tr', { hasText: orderCode })
    .first();
  await expect(row).toBeVisible({ timeout: 20_000 });
  await row.getByRole('button', { name: '通过', exact: true }).click();
  await page.getByRole('button', { name: '确认通过' }).click();

  await expect
    .poll(
      async () => {
        const response = await page.request.get(`${apiURL}/purchase/orders/${orderId}`, {
          headers
        });
        return (await response.json()).data.status;
      },
      { timeout: 45_000, intervals: [1000, 2000, 3000] }
    )
    .toBe('CONFIRMED');

  await page.request.delete(`${apiURL}/approval-flows/${flowBody.data}`, { headers });
});
