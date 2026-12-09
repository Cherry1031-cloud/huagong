import { expect, test } from '@playwright/test';
import type { APIRequestContext, Page } from '@playwright/test';

const apiUrl = process.env.E2E_API_URL || 'http://localhost:18081/api/v1';
const tenantUser = {
  userName: 'admin',
  password: 'Admin@123',
  tenantCode: ''
};

async function loginApi(request: APIRequestContext) {
  const response = await request.post(`${apiUrl}/auth/login`, {
    data: { userName: tenantUser.userName, password: tenantUser.password }
  });
  const body = await response.json();
  expect(body.code, JSON.stringify(body)).toBe('0000');
  return body.data.token as string;
}

async function loginViaUi(page: Page) {
  await page.goto('/login');
  await page.evaluate(() => localStorage.clear());
  await page.reload();
  await page.getByPlaceholder('请输入用户名').fill(tenantUser.userName);
  await page.getByPlaceholder('请输入密码').fill(tenantUser.password);
  await page.getByRole('button', { name: '确认' }).click();
  await expect(page).toHaveURL(/\/home/, { timeout: 20_000 });
}

async function post(request: APIRequestContext, token: string, path: string, data: unknown) {
  const response = await request.post(`${apiUrl}${path}`, {
    headers: { Authorization: `Bearer ${token}` },
    data
  });
  const body = await response.json();
  expect(body.code, JSON.stringify(body)).toBe('0000');
  return body.data as string;
}

test('exchange ticket generates stock and is confirmed from the web list', async ({ page, request }) => {
  const token = await loginApi(request);
  const stamp = Date.now().toString().slice(-8);
  const product = await post(request, token, '/inventory/products', {
    name: `E2E售后品${stamp}`, unit: '件', purchasePrice: 10, status: 1
  });
  const warehouse = await post(request, token, '/inventory/warehouses', {
    code: `ASWH${stamp}`, name: `E2E售后仓${stamp}`, status: 1
  });
  const stockIn = await post(request, token, '/inventory/stock-ins', {
    warehouseId: warehouse,
    items: [{ productId: product, quantity: 10 }]
  });
  await request.post(`${apiUrl}/inventory/stock-ins/${stockIn}/confirm`, {
    headers: { Authorization: `Bearer ${token}` }
  });
  const ticketNo = `E2E-AS-${stamp}`;
  await post(request, token, '/sales/after-sales', {
    ticketNo,
    type: 'EXCHANGE',
    items: [{
      productId: product,
      quantity: 1,
      warehouseId: warehouse,
      replacementProductId: product,
      replacementQuantity: 1
    }]
  });

  await loginViaUi(page);
  await page.goto('/sales/after-sale');
  await page.getByPlaceholder('售后单号 / 描述').fill(ticketNo);
  await page.getByRole('button', { name: '查询' }).first().click();
  const row = page.locator('tr', { hasText: ticketNo }).first();
  await expect(row).toBeVisible();
  await row.getByRole('button', { name: '确认换货' }).click();
  await page.getByRole('button', { name: '确认' }).last().click();
  await expect(page.getByText('换货库存已处理')).toBeVisible();
  await expect(row.getByText('已完成')).toBeVisible({ timeout: 20_000 });
});
