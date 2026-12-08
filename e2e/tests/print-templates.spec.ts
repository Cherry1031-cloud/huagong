import { expect, test } from '@playwright/test';
import type { Page } from '@playwright/test';
import { readFile } from 'node:fs/promises';

/**
 * Template printing for inventory documents and payslips.
 * Requires the standard E2E stack and the print-template seed rows.
 */
const enabled = process.env.E2E_PRINT_TEMPLATES === '1';

test.skip(!enabled, 'set E2E_PRINT_TEMPLATES=1 with the standard E2E stack running');

const tenantUser = {
  userName: process.env.E2E_TENANT_USER || 'tenant_admin',
  password: process.env.E2E_TENANT_PASSWORD || 'Admin@123',
  tenantCode: process.env.E2E_TENANT_CODE || 'tenant2'
};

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

async function printRow(page: Page, rowText: string, templateName: string,
                        expected: string) {
  const row = page
    .locator('.n-data-table-tbody .n-data-table-tr', { hasText: rowText })
    .first();
  await expect(row).toBeVisible({ timeout: 20_000 });
  await row.getByRole('button', { name: '模板打印' }).click();
  const modal = page.locator('.n-modal').last();
  await expect(modal.getByText(templateName).first()).toBeVisible();

  const downloadPromise = page.waitForEvent('download');
  await modal.getByRole('button', { name: '下载 PDF' }).click();
  const download = await downloadPromise;
  expect(download.suggestedFilename()).toContain('.pdf');
  const path = await download.path();
  const bytes = await readFile(path!);
  expect(bytes.subarray(0, 5).toString()).toBe('%PDF-');

  const popupPromise = page.waitForEvent('popup');
  await modal.getByRole('button', { name: '打印', exact: true }).click();
  const popup = await popupPromise;
  await expect(popup.locator('body')).toContainText(expected, { timeout: 10_000 });
  await popup.close();
}

test('stock-in and payslip template printing', async ({ page }) => {
  await loginViaUi(page);

  await page.goto('/inventory/stockin');
  await printRow(page, 'E2E-SIN-001', '入库单模板', 'E2E-SIN-001');

  await page.goto('/performance/payroll');
  await printRow(page, 'tenant_admin', '工资条模板', '10000');
});
