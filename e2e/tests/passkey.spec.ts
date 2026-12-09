import { expect, test } from '@playwright/test';
import type { APIRequestContext, Page } from '@playwright/test';

test.use({ baseURL: process.env.E2E_PASSKEY_BASE_URL || 'http://localhost:19527' });

const API = process.env.E2E_API_URL || 'http://localhost:8080/api/v1';

async function loginWithPassword(page: Page) {
  await page.goto('/login');
  await page.evaluate(() => localStorage.clear());
  await page.reload();
  await page.getByPlaceholder('请输入用户名').fill('admin');
  await page.getByPlaceholder('请输入密码').fill('Admin@123');
  await page.getByRole('button', { name: '确认' }).click();
  await expect(page).toHaveURL(/\/home/, { timeout: 20_000 });
}

async function cleanupPasskeys(request: APIRequestContext) {
  const login = await request.post(`${API}/auth/login`, {
    data: { userName: 'admin', password: 'Admin@123' }
  });
  const body = await login.json();
  if (body.code !== '0000') return;
  const headers = { Authorization: `Bearer ${body.data.token}` };
  const list = await request.get(`${API}/auth/webauthn/credentials`, { headers });
  const credentials = (await list.json()).data || [];
  for (const item of credentials) {
    await request.delete(`${API}/auth/webauthn/credentials/${item.id}`, { headers });
  }
}

test('registers a passkey and logs in without a password', async ({ page, request }) => {
  const cdp = await page.context().newCDPSession(page);
  await cdp.send('WebAuthn.enable');
  await cdp.send('WebAuthn.addVirtualAuthenticator', {
    options: {
      protocol: 'ctap2',
      transport: 'internal',
      hasResidentKey: true,
      hasUserVerification: true,
      isUserVerified: true,
      automaticPresenceSimulation: true
    }
  });

  try {
    await loginWithPassword(page);
    await page.goto('/user-center');
    await expect(page.getByText('Passkey（无密码登录）')).toBeVisible();
    await page.getByRole('button', { name: '添加 Passkey' }).click();
    await expect(page.getByText('Passkey 1')).toBeVisible({ timeout: 20_000 });

    await page.evaluate(() => localStorage.clear());
    await page.goto('/login');
    await page.getByPlaceholder('请输入用户名').fill('admin');
    await page.getByRole('button', { name: '使用 Passkey 登录' }).click();
    await expect(page).toHaveURL(/\/home/, { timeout: 20_000 });
  } finally {
    await cleanupPasskeys(request);
  }
});
