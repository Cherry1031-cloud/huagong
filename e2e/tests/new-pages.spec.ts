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

test('home hides the development progress card', async ({ page }) => {
  await login(page);
  await expect(page.getByText('当前进度')).toHaveCount(0);
  await expect(page.getByText('已发货未收款').first()).toBeVisible();
});

test('company management page renders and opens the create dialog', async ({ page }) => {
  await login(page);
  await page.goto('/system/company');
  await expect(page.getByText('公司管理', { exact: true }).first()).toBeVisible();
  await expect(page.getByText('用于区分三个公司主体')).toBeVisible();
  await page.getByRole('button', { name: '新增公司' }).click();
  await expect(page.getByText('新增公司').last()).toBeVisible();
});

test('product price ledger renders summaries and entries', async ({ page }) => {
  await login(page);
  await page.goto('/report/product-price');
  await expect(page.getByText('采购数量', { exact: true }).first()).toBeVisible();
  await expect(page.getByText('销售均价', { exact: true }).first()).toBeVisible();
  await expect(page.getByText('按入库/出库单据的批次与单价统计')).toBeVisible();
});

test('daily work log renders employee activity and export', async ({ page }) => {
  await login(page);
  await page.goto('/crm/work-log');
  await expect(page.getByText('员工动态', { exact: true })).toBeVisible();
  await expect(page.getByText('跟进次数', { exact: true }).first()).toBeVisible();
  await expect(page.getByRole('button', { name: '导出 Excel' })).toBeVisible();
});
