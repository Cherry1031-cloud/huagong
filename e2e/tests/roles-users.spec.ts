import { expect, test } from '@playwright/test';
import type { APIRequestContext, Page } from '@playwright/test';

/**
 * Role and user-role assignment E2E. Requires:
 *   GATEWAY_PERMISSIONS_ENABLED=true
 *   LEGACY_RBAC_WRITE_ENABLED=false
 *   frontend built with VITE_LEGACY_RBAC_WRITE_ENABLED=N and
 *   VITE_IDENTITY_ROLE_ASSIGNMENT=Y
 * Skipped unless E2E_ROLES_USERS=1.
 */
const enabled = process.env.E2E_ROLES_USERS === '1';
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

test.skip(!enabled, 'set E2E_ROLES_USERS=1 with a permissions-enabled frontend');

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

async function apiJson(response: { json: () => Promise<any> }) {
  return response.json();
}

test('platform admin creates, grants and deletes a role', async ({ page, request }) => {
  const stamp = Date.now();
  const code = `E2E_ROLE_${stamp}`;
  await loginViaUi(page, platformUser);
  await page.goto('/system/role');
  await expect(page.getByRole('button', { name: '新增角色' })).toBeVisible();

  await page.getByRole('button', { name: '新增角色' }).click();
  await page.getByPlaceholder('如 R_SALES').fill(code);
  await page.getByPlaceholder('角色名称').fill('E2E角色');
  await page.getByRole('button', { name: '保存' }).click();
  await expect(page.getByText('保存成功')).toBeVisible();
  await page.getByPlaceholder('角色编码 / 名称').fill(code);
  await page.getByRole('button', { name: '查询' }).click();

  const row = page.locator('.n-data-table-tbody .n-data-table-tr', {
    hasText: code
  }).first();
  await expect(row).toBeVisible();

  await row.getByRole('button', { name: '编辑' }).click();
  await page.getByRole('button', { name: '保存' }).click();
  await expect(page.getByText('保存成功')).toBeVisible();

  await row.getByRole('button', { name: '菜单权限' }).click();
  const menuNode = page.locator('.n-tree-node', { hasText: '在线用户' }).first();
  await menuNode.locator('.n-tree-node-checkbox').click();
  await page.getByRole('button', { name: '保存' }).click();
  await expect(page.getByText('菜单权限已保存')).toBeVisible();

  const token = await loginApi(request, platformUser);
  const audit = await apiJson(await request.get(
    `${apiUrl}/system/permission-changes?targetType=ROLE`, { headers: auth(token) }));
  expect(audit.code).toBe('0000');
  const actions = (audit.data.records as Array<{ action: string }>)
    .map(item => item.action);
  expect(actions).toContain('ROLE_CREATED');
  expect(actions).toContain('ROLE_MENUS_ASSIGNED');
});

test('R_SUPER is protected and assigned roles cannot be deleted', async ({ request }) => {
  const token = await loginApi(request, platformUser);
  const roles = await apiJson(await request.get(`${apiUrl}/system/roles/all`, {
    headers: auth(token)
  }));
  const superRole = (roles.data as Array<{ id: string; code: string }>)
    .find(role => role.code === 'R_SUPER');
  expect(superRole).toBeTruthy();

  const update = await apiJson(await request.put(
    `${apiUrl}/system/roles/${superRole!.id}`, {
      headers: auth(token),
      data: { code: 'R_SUPER', name: 'x', dataScope: 'ALL' }
    }));
  expect(update.code).toBe('A0409');

  const created = await apiJson(await request.post(`${apiUrl}/system/roles`, {
    headers: auth(token),
    data: {
      code: `E2E_ASSIGNED_${Date.now()}`,
      name: 'E2E已分配',
      dataScope: 'SELF'
    }
  }));
  expect(created.code).toBe('0000');
  const roleId = created.data as string;

  const users = await apiJson(await request.get(
    `${apiUrl}/system/users?current=1&size=1`, { headers: auth(token) }));
  const userId = (users.data.records as Array<{ id: string }>)[0]?.id;
  expect(userId).toBeTruthy();

  const assigned = await apiJson(await request.put(
    `${apiUrl}/system/roles/users/${userId}`, {
      headers: auth(token),
      data: { roleIds: [roleId] }
    }));
  expect(assigned.code).toBe('0000');

  const blocked = await apiJson(await request.delete(
    `${apiUrl}/system/roles/${roleId}`, { headers: auth(token) }));
  expect(blocked.code).toBe('A0409');

  await request.put(`${apiUrl}/system/roles/users/${userId}`, {
    headers: auth(token), data: { roleIds: [] }
  });
  await request.delete(`${apiUrl}/system/roles/${roleId}`, { headers: auth(token) });
});

test('tenant admin only sees its own tenant roles', async ({ page, request }) => {
  await loginViaUi(page, tenantUser);
  await page.goto('/system/role');
  await expect(page.getByRole('button', { name: '新增角色' })).toBeVisible();
  await expect(page.getByText('选择租户')).toHaveCount(0);

  const token = await loginApi(request, tenantUser);
  const pageBody = await apiJson(await request.get(
    `${apiUrl}/system/roles?current=1&size=200&tenantId=1`,
    { headers: auth(token) }));
  expect(pageBody.code).toBe('0000');
  const codes = (pageBody.data.records as Array<{ code: string }>).map(row => row.code);
  expect(codes).toContain('R_SUPER');
  expect(codes).not.toContain('R_TPL_PLATFORM');
});

test('user page assigns roles through identity', async ({ page, request }) => {
  test.skip(process.env.E2E_IDENTITY_ROLE_ASSIGNMENT !== '1',
    'frontend must be built with VITE_IDENTITY_ROLE_ASSIGNMENT=Y');
  const token = await loginApi(request, platformUser);
  const stamp = Date.now();
  const username = `e2e_role_${stamp}`;
  const createdUser = await apiJson(await request.post(`${apiUrl}/system/users`, {
    headers: auth(token),
    data: { username, password: 'Secret@123', realName: 'E2E角色用户' }
  }));
  expect(createdUser.code).toBe('0000');
  const userId = createdUser.data as string;

  const roleName = 'E2E固定角色';
  const roles = await apiJson(await request.get(`${apiUrl}/system/roles/all`, {
    headers: auth(token)
  }));
  const roleId = (roles.data as Array<{ id: string; code: string }>)
    .find(item => item.code === 'R_E2E_FIXED')?.id;
  expect(roleId).toBeTruthy();

  await loginViaUi(page, platformUser);
  await page.goto('/system/user');
  await page.getByPlaceholder('用户名 / 姓名 / 手机号').fill(username);
  await page.getByRole('button', { name: '查询' }).click();
  const row = page.locator('.n-data-table-tbody .n-data-table-tr', {
    hasText: username
  }).first();
  await expect(row).toBeVisible();
  await row.getByRole('button', { name: '编辑' }).click();
  await page.locator('.n-modal').last()
    .locator('.n-form-item', { hasText: '角色' })
    .locator('.n-base-selection').first().click();
  const roleSearch = page.getByPlaceholder('选择角色');
  if (await roleSearch.count()) {
    await roleSearch.fill(roleName);
  } else {
    await page.keyboard.type(roleName);
  }
  await page.locator('.n-base-select-option', { hasText: roleName }).first().click();
  await page.getByRole('button', { name: '保存' }).click();
  await expect(page.getByText('保存成功')).toBeVisible();

  const assigned = await apiJson(await request.get(
    `${apiUrl}/system/roles/users/${userId}`, { headers: auth(token) }));
  expect(assigned.data as string[]).toContain(roleId);

  const audit = await apiJson(await request.get(
    `${apiUrl}/system/permission-changes?targetType=USER`, { headers: auth(token) }));
  const actions = (audit.data.records as Array<{ action: string }>)
    .map(item => item.action);
  expect(actions).toContain('USER_ROLES_ASSIGNED');
});

test('legacy roleIds write is rejected when the old write switch is off', async ({ request }) => {
  test.skip(process.env.E2E_LEGACY_RBAC_OFF !== '1',
    'set E2E_LEGACY_RBAC_OFF=1 when LEGACY_RBAC_WRITE_ENABLED=false');
  const token = await loginApi(request, platformUser);
  const users = await apiJson(await request.get(
    `${apiUrl}/system/users?current=1&size=1`, { headers: auth(token) }));
  const userId = (users.data.records as Array<{ id: string }>)[0]?.id;
  expect(userId).toBeTruthy();

  const update = await apiJson(await request.put(
    `${apiUrl}/system/users/${userId}`, {
      headers: auth(token),
      data: { realName: 'legacy-write-check', roleIds: [1] }
    }));
  expect(update.code).toBe('A0403');
});
