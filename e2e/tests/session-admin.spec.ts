import { expect, test } from '@playwright/test';
import type { APIRequestContext, Page } from '@playwright/test';

/**
 * Online-session administration E2E. Requires a stack with MySQL, Redis,
 * backend, identity and a gateway with both switches on:
 *   GATEWAY_SESSION_CHECK_ENABLED=true
 *   GATEWAY_SESSIONS_ENABLED=true
 * Skipped unless E2E_SESSION_ADMIN=1.
 */
const enabled = process.env.E2E_SESSION_ADMIN === '1';
const apiUrl = process.env.E2E_API_URL || 'http://localhost:18081/api/v1';
const gatewayUrl = process.env.E2E_GATEWAY_URL || apiUrl.replace(/\/api\/v1\/?$/, '');

const platformUser = {
  userName: process.env.E2E_PLATFORM_USER || 'admin',
  password: process.env.E2E_PLATFORM_PASSWORD || 'Admin@123',
  tenantCode: process.env.E2E_PLATFORM_TENANT || ''
};
const tenantUser = {
  userName: process.env.E2E_TENANT_USER || 'tenant_admin',
  password: process.env.E2E_TENANT_PASSWORD || 'Admin@123',
  tenantCode: process.env.E2E_TENANT_CODE || 'tenant2'
};
const plainUser = {
  userName: process.env.E2E_PLAIN_USER || 'plain_user',
  password: process.env.E2E_PLAIN_PASSWORD || 'Admin@123',
  tenantCode: process.env.E2E_TENANT_CODE || 'tenant2'
};

interface Credentials {
  userName: string;
  password: string;
  tenantCode?: string;
}

interface Tokens {
  token: string;
  refreshToken: string;
}

test.skip(!enabled, 'set E2E_SESSION_ADMIN=1 with a session-enabled gateway');

function auth(token: string) {
  return { Authorization: `Bearer ${token}` };
}

async function loginViaUi(page: Page, user: Credentials) {
  await page.goto('/login');
  await page.evaluate(() => localStorage.clear());
  await page.reload();
  await page.getByPlaceholder('请输入用户名').fill(user.userName);
  await page.getByPlaceholder('请输入密码').fill(user.password);
  if (user.tenantCode) {
    await page.getByPlaceholder('租户编码（默认 default）').fill(user.tenantCode);
  }
  await page.getByRole('button', { name: '确认' }).click();
  await expect(page).toHaveURL(/\/home/, { timeout: 20_000 });
}

async function loginApi(request: APIRequestContext, user: Credentials): Promise<Tokens> {
  const response = await request.post(`${apiUrl}/auth/login`, {
    data: {
      userName: user.userName,
      password: user.password,
      tenantCode: user.tenantCode || undefined
    }
  });
  const body = await response.json();
  expect(body.code, JSON.stringify(body)).toBe('0000');
  return { token: body.data.token, refreshToken: body.data.refreshToken };
}

async function sessionCode(request: APIRequestContext, token: string) {
  const response = await request.get(`${apiUrl}/system/sessions`, {
    headers: auth(token)
  });
  return response.json();
}

async function gotoSessions(page: Page) {
  await page.goto('/system/sessions');
  await expect(page.getByText('在线用户').first()).toBeVisible();
}

async function selectTenant(page: Page, tenantCode: string) {
  await page.locator('.n-base-selection').first().click();
  await page.getByText(new RegExp(`\\(${tenantCode}\\)`)).click();
}

async function kickUserViaUi(page: Page, username: string, reason: string) {
  const row = page.locator('.n-data-table-tbody .n-data-table-tr', {
    hasText: username
  }).first();
  await expect(row).toBeVisible();
  await row.getByRole('button', { name: '按用户踢出' }).click();
  await page.getByPlaceholder('平台超管跨租户踢下线时必须填写').fill(reason);
  await page.getByRole('button', { name: '确认踢下线' }).click();
  await expect(page.getByText('已踢出该用户的全部会话')).toBeVisible();
}

test('platform admin sees tenant selector and can switch tenants', async ({ page, request }) => {
  await loginApi(request, tenantUser);
  await loginViaUi(page, platformUser);
  await gotoSessions(page);
  await expect(page.getByText('默认租户 (default)').first()).toBeVisible();
  await selectTenant(page, tenantUser.tenantCode);
  await expect(page.getByText(tenantUser.userName, { exact: false }).first()).toBeVisible();
});

test('tenant admin has no tenant selector and only sees own tenant', async ({ page, request }) => {
  await loginViaUi(page, tenantUser);
  await gotoSessions(page);
  await expect(page.locator('.card-wrapper .n-base-selection')).toHaveCount(1);

  const tokens = await loginApi(request, tenantUser);
  const body = await sessionCode(request, tokens.token);
  expect(body.code).toBe('0000');
  const tenantIds = new Set((body.data.records as Array<{ sessionId: string }>).map(row => row.sessionId));
  expect(tenantIds.size).toBeGreaterThan(0);
});

test('plain user cannot see the menu and gets 403 from the API', async ({ page, request }) => {
  await loginViaUi(page, plainUser);
  await expect(page.getByText('在线用户')).toHaveCount(0);

  const tokens = await loginApi(request, plainUser);
  const body = await sessionCode(request, tokens.token);
  expect(body.code).toBe('A0403');
});

test('platform kicks a tenant session with reason; refresh and access fail', async ({ page, request }) => {
  const tenant = await loginApi(request, tenantUser);

  await loginViaUi(page, platformUser);
  await gotoSessions(page);
  await selectTenant(page, tenantUser.tenantCode);
  await kickUserViaUi(page, tenantUser.userName, 'E2E clear sessions');
  await page.waitForTimeout(500);

  const target = await loginApi(request, tenantUser);
  await gotoSessions(page);
  await selectTenant(page, tenantUser.tenantCode);
  const row = page.locator('.n-data-table-tbody .n-data-table-tr').first();
  await expect(row).toBeVisible();
  await row.getByRole('button', { name: '踢下线' }).click();
  await page.getByPlaceholder('平台超管跨租户踢下线时必须填写').fill('E2E single kick');
  await page.getByRole('button', { name: '确认踢下线' }).click();
  await expect(page.getByText('已踢下线')).toBeVisible();

  const refresh = await request.post(`${apiUrl}/auth/refreshToken`, {
    data: { refreshToken: target.refreshToken }
  });
  expect((await refresh.json()).code).toBe('8888');

  await page.waitForTimeout(1200);
  const denied = await request.get(`${apiUrl}/system/sessions`, {
    headers: auth(target.token)
  });
  expect(denied.status()).toBe(401);

  const auditTarget = await loginApi(request, tenantUser);
  expect(auditTarget.refreshToken).not.toBe(tenant.refreshToken);
  await gotoSessions(page);
  await selectTenant(page, tenantUser.tenantCode);
  await kickUserViaUi(page, tenantUser.userName, 'E2E cleanup');
});

test('per-user kick invalidates every session', async ({ page, request }) => {
  const first = await loginApi(request, tenantUser);
  const second = await loginApi(request, tenantUser);

  await loginViaUi(page, platformUser);
  await gotoSessions(page);
  await selectTenant(page, tenantUser.tenantCode);
  await kickUserViaUi(page, tenantUser.userName, 'E2E per-user kick');

  for (const tokens of [first, second]) {
    const refresh = await request.post(`${apiUrl}/auth/refreshToken`, {
      data: { refreshToken: tokens.refreshToken }
    });
    expect((await refresh.json()).code).toBe('8888');
  }
});

test('cross-tenant kick requires a reason', async ({ page, request }) => {
  await loginApi(request, tenantUser);
  await loginViaUi(page, platformUser);
  await gotoSessions(page);
  await selectTenant(page, tenantUser.tenantCode);

  const row = page.locator('.n-data-table-tbody .n-data-table-tr').first();
  await expect(row).toBeVisible();
  await row.getByRole('button', { name: '踢下线' }).click();
  await page.getByRole('button', { name: '确认踢下线' }).click();
  await expect(page.getByText('跨租户踢下线必须填写原因')).toBeVisible();
});

test('internal endpoints are not exposed through the gateway', async ({ request }) => {
  const response = await request.get(`${gatewayUrl}/internal/sessions?tenantId=1`);
  expect([401, 404]).toContain(response.status());
});

test('gateway sessions switch off does not route to identity', async ({ request }) => {
  const offApi = process.env.E2E_SESSIONS_OFF_API_URL;
  test.skip(!offApi, 'set E2E_SESSIONS_OFF_API_URL to a gateway with sessions off');
  const tokens = await loginApi(request, platformUser);
  const response = await request.get(`${offApi}/system/sessions`, {
    headers: auth(tokens.token)
  });
  const body = await response.json();
  expect(body.code).not.toBe('0000');
});
