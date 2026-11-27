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

test('mobile pages serve both boss and employee scenarios', async ({ page }) => {
  await login(page);

  await page.goto('/m/home');
  await expect(page.getByText('移动工作台').first()).toBeVisible();
  await expect(page.getByText('快捷查询')).toBeVisible();

  await page.getByText('我的').last().click();
  await expect(page).toHaveURL(/\/m\/me/);
  await expect(page.getByText('我的工资条')).toBeVisible();
  await expect(page.getByRole('button', { name: '编辑资料' })).toBeVisible();
  await expect(page.getByRole('button', { name: '退出登录' })).toBeVisible();

  await page.goto('/m/customers');
  await expect(page.getByText('客户查询').first()).toBeVisible();
  await expect(page.getByPlaceholder('客户名称 / 编码')).toBeVisible();

  await page.goto('/m/contracts');
  await expect(page.getByText('合同查询').first()).toBeVisible();
  await expect(page.getByPlaceholder('合同号 / 标题 / 客户')).toBeVisible();

  await page.goto('/m/stock');
  await expect(page.getByText('库存查询').first()).toBeVisible();
  await expect(page.getByPlaceholder('产品名称 / 编码')).toBeVisible();

  await page.goto('/m/attendance');
  await expect(page.getByText('考勤打卡').first()).toBeVisible();
  await expect(page.getByText('本月记录')).toBeVisible();

  await page.goto('/m/leave');
  await expect(page.getByText('请假').first()).toBeVisible();
  await expect(page.getByText('发起请假')).toBeVisible();
  await expect(page.getByRole('button', { name: '提交申请' })).toBeVisible();
});
