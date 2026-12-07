import { expect, test } from '@playwright/test';
import type { APIRequestContext, Page } from '@playwright/test';

/**
 * Permission-template E2E. Requires identity + gateway with
 * GATEWAY_PERMISSIONS_ENABLED=true and backend migrations V87-V89.
 * Skipped unless E2E_PERMISSION_TEMPLATES=1.
 */
const enabled = process.env.E2E_PERMISSION_TEMPLATES === '1';
const apiUrl = process.env.E2E_API_URL || 'http://localhost:18081/api/v1';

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
const platformRoleName = process.env.E2E_PLATFORM_ROLE || 'E2E平台角色';
const tenantRoleName = process.env.E2E_TENANT_ROLE || 'E2E权限角色';

test.skip(!enabled, 'set E2E_PERMISSION_TEMPLATES=1 with permissions gateway');

function auth(token: string) {
  return { Authorization: `Bearer ${token}` };
}

async function loginViaUi(page: Page, user: typeof platformUser) {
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

async function loginApi(request: APIRequestContext, user: typeof platformUser) {
  const response = await request.post(`${apiUrl}/auth/login`, {
    data: {
      userName: user.userName,
      password: user.password,
      tenantCode: user.tenantCode || undefined
    }
  });
  const body = await response.json();
  expect(body.code, JSON.stringify(body)).toBe('0000');
  return body.data.token as string;
}

async function gotoTemplates(page: Page) {
  await page.goto('/system/permission-templates');
  await expect(page.getByText('权限模板', { exact: true }).first()).toBeVisible();
}

async function createTemplate(page: Page, code: string, name: string) {
  await page.getByRole('button', { name: '新增模板' }).click();
  await page.getByPlaceholder('如 TPL-SALES').fill(code);
  await page.getByPlaceholder('模板名称').fill(name);
  await page.getByPlaceholder('权限码 / 部门 ID', { exact: true }).first()
    .fill('system:session:query');
  await page.getByRole('button', { name: '保存' }).click();
  await expect(page.getByText('保存成功')).toBeVisible();
}

async function applyTemplate(page: Page, code: string, roleName: string) {
  const row = page.locator('.n-data-table-tbody .n-data-table-tr', {
    hasText: code
  }).first();
  await expect(row).toBeVisible();
  await row.getByRole('button', { name: '应用到角色' }).click();
  await page.locator('.n-modal').last().locator('.n-base-selection').first().click();
  await page.keyboard.type(roleName);
  await page.keyboard.press('Enter');
  await page.locator('.n-modal').last().getByRole('button', { name: '应用', exact: true }).click();
  await expect(page.getByText(/已应用：/)).toBeVisible();
}

test('platform admin creates and applies a template, audit is visible', async ({ page }) => {
  const stamp = Date.now();
  const code = `TPL-E2E-${stamp}`;
  await loginViaUi(page, platformUser);
  await gotoTemplates(page);
  await expect(page.locator('.card-wrapper .n-base-selection')).toHaveCount(2);

  await createTemplate(page, code, 'E2E平台模板');
  await applyTemplate(page, code, platformRoleName);
  await expect(page.getByText('TEMPLATE_APPLIED').first()).toBeVisible();
});

test('tenant admin manages only its own tenant templates', async ({ page }) => {
  const stamp = Date.now();
  const code = `TPL-T2-${stamp}`;
  await loginViaUi(page, tenantUser);
  await gotoTemplates(page);
  await expect(page.locator('.card-wrapper .n-base-selection')).toHaveCount(1);

  await createTemplate(page, code, 'E2E租户模板');
  await applyTemplate(page, code, tenantRoleName);
  await expect(page.getByText('TEMPLATE_APPLIED').first()).toBeVisible();
});

test('template applies company scope and mobile-only menus', async ({ request }) => {
  const token = await loginApi(request, tenantUser);
  const headers = auth(token);
  const suffix = Date.now();

  const companies = await (await request.get(`${apiUrl}/system/companies/my`, { headers })).json();
  expect(companies.code, JSON.stringify(companies)).toBe('0000');
  const companyId = companies.data?.[0]?.id;
  test.skip(!companyId, 'tenant has no company');

  const roles = await (await request.get(`${apiUrl}/system/roles/all`, { headers })).json();
  const role = (roles.data || []).find((item: { name: string }) => item.name === tenantRoleName);
  test.skip(!role, `role ${tenantRoleName} missing`);

  const tree = await (await request.get(`${apiUrl}/system/roles/menu-tree`, { headers })).json();
  const mobileRoot = (tree.data || []).find(
    (item: { routeName: string }) => item.routeName === 'mobile'
  );
  const stack = mobileRoot ? [...(mobileRoot.children || [])] : [];
  let mobileMenu: { id: string; permission: string | null } | undefined;
  while (stack.length && !mobileMenu) {
    const node = stack.shift();
    if (node.type !== 'M') {
      mobileMenu = node;
      break;
    }
    stack.push(...(node.children || []));
  }
  test.skip(!mobileMenu, 'tenant has no mobile menu');
  const mobileValue = mobileMenu!.permission || mobileMenu!.id;

  const created = await (
    await request.post(`${apiUrl}/system/permission-templates`, {
      headers,
      data: {
        code: `TPL-SCOPE-${suffix}`,
        name: 'E2E公司移动模板',
        scopeType: 'ROLE',
        items: [
          { itemType: 'COMPANY', itemValue: companyId },
          { itemType: 'MOBILE', itemValue: mobileValue }
        ]
      }
    })
  ).json();
  expect(created.code, JSON.stringify(created)).toBe('0000');

  const applied = await (
    await request.post(`${apiUrl}/system/permission-templates/${created.data}/apply`, {
      headers,
      data: { roleId: role!.id }
    })
  ).json();
  expect(applied.code, JSON.stringify(applied)).toBe('0000');
  expect(applied.data.companyCount).toBe(1);
  expect(applied.data.menuCount).toBeGreaterThan(0);

  const view = await (await request.get(`${apiUrl}/system/roles/${role!.id}`, { headers })).json();
  expect(view.data.companyIds).toContain(companyId);
  expect(view.data.menuIds).toContain(mobileMenu!.id);
  expect(view.data.menuIds).toContain(mobileRoot!.id);
});

test('plain user cannot see the menu and gets 403 from the API', async ({ page, request }) => {
  await loginViaUi(page, plainUser);
  await expect(page.getByText('权限模板')).toHaveCount(0);

  const token = await loginApi(request, plainUser);
  const response = await request.get(`${apiUrl}/system/permission-templates`, {
    headers: auth(token)
  });
  expect((await response.json()).code).toBe('A0403');
});

test('permissions gateway switch off does not route to identity', async ({ request }) => {
  const offApi = process.env.E2E_PERMISSIONS_OFF_API_URL;
  test.skip(!offApi, 'set E2E_PERMISSIONS_OFF_API_URL to a gateway with permissions off');
  const token = await loginApi(request, platformUser);
  const response = await request.get(`${offApi}/system/permission-templates`, {
    headers: auth(token)
  });
  expect((await response.json()).code).not.toBe('0000');
});
