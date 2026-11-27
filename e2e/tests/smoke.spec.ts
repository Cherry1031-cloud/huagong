import { expect, test } from '@playwright/test';
import type { Page } from '@playwright/test';

async function login(page: Page) {
  await page.goto('/login');
  await page.evaluate(() => localStorage.clear());
  await page.reload();
  await page.getByPlaceholder('请输入用户名').fill('admin');
  await page.getByPlaceholder('请输入密码').fill('Admin@123');
  await page.getByRole('button', { name: '确认' }).click();
  await expect(page).toHaveURL(/\/home/, { timeout: 20_000 });
}

test('login lands on the dashboard', async ({ page }) => {
  await login(page);
  await expect(page.locator('h2', { hasText: '工作台' })).toBeVisible();
  await expect(page.getByText('系统运行正常')).toBeVisible();
});

test('invoice reconciliation page renders', async ({ page }) => {
  await login(page);
  await page.goto('/finance/invoice/recon');
  await expect(page.getByText('发票应收对账', { exact: true }).first()).toBeVisible();
  await expect(page.getByText('合同编号 / 标题 / 客户')).toBeVisible();
  await expect(page.getByText('合同数', { exact: true }).first()).toBeVisible();

  const downloadPromise = page.waitForEvent('download');
  await page.getByRole('button', { name: '导出' }).click();
  const download = await downloadPromise;
  expect(download.suggestedFilename()).toContain('发票应收对账');
});

test('tenant billing modal opens', async ({ page }) => {
  await login(page);
  await page.goto('/system/tenant');
  await expect(page.getByRole('button', { name: '新增租户' })).toBeVisible();
  const firstRow = page.locator('.n-data-table-tbody .n-data-table-tr').first();
  await expect(firstRow).toBeVisible();
  await firstRow.getByRole('button', { name: '账单' }).click();
  await expect(page.getByRole('heading', { name: '生成账单' })).toBeVisible();
  await expect(page.getByText(/当前套餐：/)).toBeVisible();
});
