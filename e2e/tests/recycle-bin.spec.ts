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

test('recycle bin page renders entity picker and batch actions', async ({ page }) => {
  await login(page);
  await page.goto('/manage/recycle');
  await expect(page.getByText('回收站', { exact: true }).first()).toBeVisible();
  await expect(page.getByPlaceholder('名称关键字')).toBeVisible();
  await expect(page.getByRole('button', { name: '批量恢复' })).toBeVisible();
  await expect(page.getByRole('button', { name: '批量彻底删除' })).toBeVisible();
  await expect(page.getByText('客户', { exact: true }).first()).toBeVisible();
});
