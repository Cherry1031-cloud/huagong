import { expect, test } from '@playwright/test';
import type { Page } from '@playwright/test';

/**
 * Approval flow designer E2E: countersign mode and amount condition.
 * Requires the session E2E stack plus seed menu 9640.
 * Skipped unless E2E_APPROVAL_FLOW=1.
 */
const enabled = process.env.E2E_APPROVAL_FLOW === '1';

const tenantUser = {
  userName: process.env.E2E_TENANT_USER || 'tenant_admin',
  password: process.env.E2E_TENANT_PASSWORD || 'Admin@123',
  tenantCode: process.env.E2E_TENANT_CODE || 'tenant2'
};

test.skip(!enabled, 'set E2E_APPROVAL_FLOW=1 with the approval-flow seed applied');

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

test('designer saves countersign step with amount condition', async ({ page }) => {
  const stamp = Date.now();
  const name = `E2E审批流程${String(stamp).slice(-5)}`;

  await loginViaUi(page);
  await page.goto('/approval/flow');
  await expect(page.getByText('按业务类型与金额阈值匹配', { exact: false }).first()).toBeVisible();

  await page.getByRole('button', { name: '新增流程' }).click();
  const modal = page.locator('.n-modal').last();
  await modal.locator('.n-form-item', { hasText: '流程名称' }).locator('input').fill(name);

  await modal.locator('.step-role').first().click();
  await page.keyboard.type('R_SALES');
  await page.keyboard.press('Enter');

  await modal.locator('.step-approval-mode').first().click();
  await page.getByText('会签（全部人）').last().click();

  await modal.locator('.step-condition').first().click();
  await page.getByText('金额 ≥', { exact: true }).last().click();
  await modal.locator('.step-condition-amount').locator('input').fill('100');

  await modal.getByRole('button', { name: '保存' }).click();
  await expect(page.getByText('保存成功').first()).toBeVisible();

  const row = page.locator('.n-data-table-tbody .n-data-table-tr', { hasText: name }).first();
  await expect(row).toContainText('［会签］');
  await expect(row).toContainText('金额 ≥ 100.00');

  await row.getByRole('button', { name: '删除' }).click();
  await page.getByRole('button', { name: '确认', exact: true }).last().click();
  await expect(page.getByText('已删除').first()).toBeVisible();
});
