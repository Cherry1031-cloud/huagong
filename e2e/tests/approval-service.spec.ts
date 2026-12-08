import { expect, test } from '@playwright/test';
import type { Page } from '@playwright/test';

/**
 * Approval-service E2E: the designer and approval center must work through a
 * gateway whose GATEWAY_APPROVAL_ENABLED routes approval endpoints to the
 * standalone service. Requires the approval E2E stack.
 */
const enabled = process.env.E2E_APPROVAL_SERVICE === '1';
const baseURL = process.env.E2E_APPROVAL_BASE_URL || 'http://127.0.0.1:19528';
const apiURL = process.env.E2E_APPROVAL_API_URL || 'http://127.0.0.1:18083/api/v1';

test.skip(!enabled, 'set E2E_APPROVAL_SERVICE=1 with the approval-service stack running');
test.use({ baseURL });

const tenantUser = {
  userName: process.env.E2E_TENANT_USER || 'tenant_admin',
  password: process.env.E2E_TENANT_PASSWORD || 'Admin@123',
  tenantCode: process.env.E2E_TENANT_CODE || 'tenant2'
};

async function loginViaUi(page: Page) {
  await page.goto('/login', { waitUntil: 'domcontentloaded' });
  await page.evaluate(() => localStorage.clear());
  await page.reload({ waitUntil: 'domcontentloaded' });
  await page.getByPlaceholder('请输入用户名').fill(tenantUser.userName);
  await page.getByPlaceholder('请输入密码').fill(tenantUser.password);
  await page.getByPlaceholder('租户编码（默认 default）').fill(tenantUser.tenantCode);
  await page.getByRole('button', { name: '确认' }).click();
  await expect(page).toHaveURL(/\/home/, { timeout: 20_000 });
}

async function token(page: Page) {
  return page.evaluate(() => {
    const raw = localStorage.getItem('SOY_token') || localStorage.getItem('token');
    return raw ? JSON.parse(raw) : null;
  });
}

test('designer, submit and approve through approval-service', async ({ page }) => {
  const stamp = Date.now();
  const name = `E2E服务审批${String(stamp).slice(-6)}`;

  await loginViaUi(page);
  await page.goto('/approval/flow', { waitUntil: 'domcontentloaded' });
  await expect(page.getByText('按业务类型与金额阈值匹配', { exact: false }).first()).toBeVisible();

  await page.getByRole('button', { name: '新增流程' }).click();
  const modal = page.locator('.n-modal').last();
  await modal.locator('.n-form-item', { hasText: '流程名称' }).locator('input').fill(name);
  await modal.locator('.step-role').first().click();
  await page.keyboard.type('R_SALES');
  await page.keyboard.press('Enter');
  await modal.getByRole('button', { name: '保存' }).click();
  await expect(page.getByText('保存成功').first()).toBeVisible();

  const row = page.locator('.n-data-table-tbody .n-data-table-tr', { hasText: name }).first();
  await expect(row).toBeVisible();

  const authorization = `Bearer ${await token(page)}`;
  const definitions = await page.request.get(`${apiURL}/approval/definitions`, {
    headers: { Authorization: authorization },
    params: { page: 1, size: 50 }
  });
  expect(definitions.status(), await definitions.text()).toBe(200);
  const definitionBody = await definitions.json();
  expect(definitionBody.code).toBe('0000');
  const definition = definitionBody.data.records.find(
    (item: { name: string }) => item.name === name
  );
  expect(definition).toBeTruthy();

  const submitted = await page.request.post(`${apiURL}/approval/instances`, {
    headers: { Authorization: authorization },
    data: {
      definitionCode: definition.code,
      bizId: stamp,
      bizNo: `E2E-SVC-${stamp}`,
      title: name,
      amount: 200,
      payload: '{}'
    }
  });
  expect(submitted.ok()).toBeTruthy();
  const submittedBody = await submitted.json();
  expect(submittedBody.code).toBe('0000');

  await page.goto('/approval/center', { waitUntil: 'domcontentloaded' });
  const instanceRow = page
    .locator('.n-data-table-tbody .n-data-table-tr', { hasText: name })
    .first();
  await expect(instanceRow).toBeVisible();
  await instanceRow.getByRole('button', { name: '通过', exact: true }).click();
  await page.getByRole('button', { name: '确认通过' }).click();
  await expect(page.getByText('已通过').first()).toBeVisible();

  await page.goto('/approval/flow', { waitUntil: 'domcontentloaded' });
  const cleanupRow = page
    .locator('.n-data-table-tbody .n-data-table-tr', { hasText: name })
    .first();
  await cleanupRow.getByRole('button', { name: '删除' }).click();
  await page.getByRole('button', { name: '确认', exact: true }).last().click();
  await expect(page.getByText('已删除').first()).toBeVisible();
});

test('countersign requires both role members through the service', async ({ page }) => {
  const stamp = Date.now();
  const name = `E2E会签${String(stamp).slice(-6)}`;

  await loginViaUi(page);
  await page.goto('/approval/flow', { waitUntil: 'domcontentloaded' });
  await page.getByRole('button', { name: '新增流程' }).click();
  const modal = page.locator('.n-modal').last();
  await modal.locator('.n-form-item', { hasText: '流程名称' }).locator('input').fill(name);
  await modal.locator('.step-role').first().click();
  await page.keyboard.type('R_SALES');
  await page.keyboard.press('Enter');
  await modal.locator('.step-approval-mode').first().click();
  await page.getByText('会签（全部人）').last().click();
  await modal.getByRole('button', { name: '保存' }).click();
  await expect(page.getByText('保存成功').first()).toBeVisible();

  const authorization = `Bearer ${await token(page)}`;
  const definitions = await page.request.get(`${apiURL}/approval/definitions`, {
    headers: { Authorization: authorization },
    params: { page: 1, size: 100, keyword: name }
  });
  const definitionBody = await definitions.json();
  expect(definitionBody.code).toBe('0000');
  const definition = definitionBody.data.records.find(
    (item: { name: string }) => item.name === name
  );
  expect(definition).toBeTruthy();

  const submitted = await page.request.post(`${apiURL}/approval/instances`, {
    headers: { Authorization: authorization },
    data: {
      definitionCode: definition.code,
      bizId: stamp,
      bizNo: `E2E-CS-${stamp}`,
      title: name,
      amount: 300,
      payload: '{}'
    }
  });
  expect((await submitted.json()).code).toBe('0000');

  await page.goto('/approval/center', { waitUntil: 'domcontentloaded' });
  const firstRow = page
    .locator('.n-data-table-tbody .n-data-table-tr', { hasText: name })
    .first();
  await expect(firstRow).toBeVisible();
  await firstRow.getByRole('button', { name: '通过', exact: true }).click();
  await page.getByRole('button', { name: '确认通过' }).click();
  await expect(page.getByText('已通过').first()).toBeVisible();

  await page.reload({ waitUntil: 'domcontentloaded' });
  const pendingRow = page
    .locator('.n-data-table-tbody .n-data-table-tr', { hasText: name })
    .first();
  await expect(pendingRow).toContainText('审批中');
  await pendingRow.getByRole('button', { name: '通过', exact: true }).click();
  await page.getByRole('button', { name: '确认通过' }).click();
  await expect(page.getByText('已通过').first()).toBeVisible();

  await page.reload({ waitUntil: 'domcontentloaded' });
  const approvedRow = page
    .locator('.n-data-table-tbody .n-data-table-tr', { hasText: name })
    .first();
  await expect(approvedRow).toContainText('已通过');

  await page.goto('/approval/flow', { waitUntil: 'domcontentloaded' });
  const cleanupRow = page
    .locator('.n-data-table-tbody .n-data-table-tr', { hasText: name })
    .first();
  await cleanupRow.getByRole('button', { name: '删除' }).click();
  await page.getByRole('button', { name: '确认', exact: true }).last().click();
  await expect(page.getByText('已删除').first()).toBeVisible();
});

test('callback operations page lists a failed delivery and replays it', async ({ page }) => {
  await loginViaUi(page);
  await page.goto('/system/approval-callbacks', { waitUntil: 'domcontentloaded' });
  await expect(page.getByText('审批回调', { exact: true }).first()).toBeVisible();

  await page.locator('.callback-status').click();
  await page.getByText('失败', { exact: true }).last().click();

  const row = page
    .locator('.n-data-table-tbody .n-data-table-tr', { hasText: 'E2E-CB-FAILED' })
    .first();
  await expect(row).toBeVisible();
  await expect(row).toContainText('simulated callback failure');

  await row.getByRole('button', { name: '重放' }).click();
  await page.getByRole('button', { name: '确认', exact: true }).last().click();
  await expect(page.getByText('已重新入队').first()).toBeVisible();
  await expect(row).toHaveCount(0);
});
