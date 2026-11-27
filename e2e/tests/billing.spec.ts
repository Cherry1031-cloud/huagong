import { expect, test } from '@playwright/test';
import type { APIRequestContext, Page } from '@playwright/test';

const API = process.env.E2E_API_URL || 'http://localhost:8080/api/v1';

async function apiLogin(request: APIRequestContext) {
  const res = await request.post(`${API}/auth/login`, {
    data: { userName: 'admin', password: 'Admin@123' }
  });
  const body = await res.json();
  expect(body.code).toBe('0000');
  return body.data.token as string;
}

async function login(page: Page) {
  await page.goto('/login');
  await page.evaluate(() => localStorage.clear());
  await page.reload();
  await page.getByPlaceholder('请输入用户名').fill('admin');
  await page.getByPlaceholder('请输入密码').fill('Admin@123');
  await page.getByRole('button', { name: '确认' }).click();
  await expect(page).toHaveURL(/\/home/, { timeout: 20_000 });
}

test('tenant bill can be generated and paid from the UI', async ({ page, request }) => {
  const token = await apiLogin(request);
  const headers = { Authorization: `Bearer ${token}` };
  const code = `e2ebill${String(Date.now()).slice(-6)}`;

  const createRes = await request.post(`${API}/system/tenants`, {
    headers,
    data: {
      code,
      name: `E2E 计费租户 ${code}`,
      adminUsername: 'admin',
      adminPassword: 'Admin@123',
      plan: 'STANDARD',
      maxUsers: 10,
      status: 1
    }
  });
  expect((await createRes.json()).code).toBe('0000');

  await login(page);
  await page.goto('/system/tenant');
  await page.getByPlaceholder('租户编码 / 名称').fill(code);
  await page.getByRole('button', { name: '查询' }).click();

  const row = page.locator('.n-data-table-tbody .n-data-table-tr').filter({ hasText: code });
  await expect(row).toBeVisible();
  await row.getByRole('button', { name: '账单' }).click();
  await expect(page.getByText(`租户账单 - E2E 计费租户 ${code}`)).toBeVisible();

  await page.getByRole('button', { name: '生成账单' }).click();
  await expect(page.getByText('未支付')).toBeVisible();
  await expect(page.getByText('199.00').first()).toBeVisible();
  await expect(page.getByText(/催缴记录（\d+）/)).toBeVisible();

  await page.getByRole('button', { name: '支付链接' }).click();
  await expect(page.getByText('在线支付')).toBeVisible();
  await expect(page.getByText(/^PAY\d+/)).toBeVisible();
  await expect(page.getByRole('button', { name: '复制链接' })).toBeVisible();
  await page.getByRole('button', { name: '关闭' }).click();

  await page.getByRole('button', { name: '收款' }).click();
  await page.locator('.n-popconfirm').getByRole('button', { name: '确认' }).click();
  await expect(page.getByText('已支付')).toBeVisible({ timeout: 15_000 });
});
