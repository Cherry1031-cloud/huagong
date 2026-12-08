import { expect, test } from '@playwright/test';
import type { APIRequestContext, Page } from '@playwright/test';

/**
 * Report center E2E: catalog query/export and custom report lifecycle.
 * Requires the session E2E stack plus report seed menus (9670/9671).
 * Skipped unless E2E_REPORTS=1.
 */
const enabled = process.env.E2E_REPORTS === '1';
const apiUrl = process.env.E2E_API_URL || 'http://localhost:18081/api/v1';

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

test.skip(!enabled, 'set E2E_REPORTS=1 with the report seed applied');

async function loginApi(request: APIRequestContext, user: typeof tenantUser) {
  const response = await request.post(`${apiUrl}/auth/login`, {
    data: { userName: user.userName, password: user.password, tenantCode: user.tenantCode }
  });
  const body = await response.json();
  expect(body.code, JSON.stringify(body)).toBe('0000');
  return body.data.token as string;
}

async function loginViaUi(page: Page, user: typeof tenantUser) {
  await page.goto('/login');
  await page.evaluate(() => localStorage.clear());
  await page.reload();
  await page.getByPlaceholder('请输入用户名').fill(user.userName);
  await page.getByPlaceholder('请输入密码').fill(user.password);
  await page.getByPlaceholder('租户编码（默认 default）').fill(user.tenantCode);
  await page.getByRole('button', { name: '确认' }).click();
  await expect(page).toHaveURL(/\/home/, { timeout: 20_000 });
}

test('built-in report queries filtered rows and exports Excel', async ({ page }) => {
  await loginViaUi(page, tenantUser);
  await page.goto('/system/reports');
  await expect(page.getByText('报表目录')).toBeVisible();

  await page.getByText('销售合同明细', { exact: true }).first().click();
  await expect(page.getByText('合同编号').first()).toBeVisible();

  await page.getByText('图表', { exact: true }).click();
  const chartSummary = page.locator('.chart-summary');
  await expect(chartSummary).toHaveText(/图表汇总全部 \d+ 条/);
  const charted = Number((await chartSummary.innerText()).match(/\d+/)?.[0]);
  expect(charted).toBeGreaterThanOrEqual(25);
  await expect(page.locator('.report-center canvas').first()).toBeVisible();
  await page.locator('.chart-type').click();
  await page.getByText('饼图', { exact: true }).last().click();
  await expect(page.locator('.report-center canvas').first()).toBeVisible();
  await page.getByText('表格', { exact: true }).click();

  await page.getByPlaceholder('请输入关键字').fill('E2E-CT');
  await page.getByRole('button', { name: '查询' }).click();
  await expect(page.getByText('E2E-CT-001').first()).toBeVisible();

  const downloadPromise = page.waitForEvent('download');
  await page.getByRole('button', { name: '导出 Excel' }).click();
  const download = await downloadPromise;
  expect(download.suggestedFilename()).toContain('销售合同明细');
});

test('chart warns when the result exceeds the aggregation cap', async ({ page }) => {
  await loginViaUi(page, tenantUser);
  await page.route('**/api/v1/reports/SALES_CONTRACT_LIST/query', async route => {
    const rows = Array.from({ length: 200 }, (_item, index) => [
      `CAP-${index}`,
      `超量合同${index}`,
      'E2E客户',
      'DRAFT',
      '2026-12-01',
      100,
      '2026-12-01 10:00:00'
    ]);
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        code: '0000',
        msg: '成功',
        data: {
          columns: [
            { key: 'code', label: '合同编号' },
            { key: 'title', label: '合同标题' },
            { key: 'customerName', label: '客户' },
            { key: 'status', label: '状态' },
            { key: 'signDate', label: '签约日期' },
            { key: 'totalAmount', label: '合同金额' },
            { key: 'createdAt', label: '创建时间' }
          ],
          rows,
          total: 6000,
          page: 1,
          size: 200
        }
      })
    });
  });

  await page.goto('/system/reports');
  await page.getByText('销售合同明细', { exact: true }).first().click();
  await page.getByText('图表', { exact: true }).click();
  const warning = page.locator('.chart-truncated');
  await expect(warning).toBeVisible({ timeout: 20_000 });
  await expect(warning).toContainText('仅汇总前 5000 行');
});

test('custom report is designed, run and deleted', async ({ page, request }) => {
  const stamp = Date.now();
  const name = `E2E自定义报表${String(stamp).slice(-5)}`;
  const token = await loginApi(request, tenantUser);
  const headers = { Authorization: `Bearer ${token}` };

  const forwardReference = await (
    await request.post(`${apiUrl}/reports/custom`, {
      headers,
      data: {
        name: `E2E前向引用${String(stamp).slice(-5)}`,
        sourceKey: 'SALES_CONTRACT',
        fields: ['totalAmount'],
        filters: [],
        computedFields: [
          { key: 'firstValue', label: '先定义', expression: 'laterValue * 2' },
          { key: 'laterValue', label: '后定义', expression: 'totalAmount' }
        ],
        shared: false
      }
    })
  ).json();
  expect(forwardReference.code, JSON.stringify(forwardReference)).toBe('A0400');

  try {
    await loginViaUi(page, tenantUser);
    await page.goto('/system/reports/custom');
    await page.getByRole('button', { name: '新建自定义报表' }).click();
    const drawer = page.locator('.n-drawer').last();

    await drawer.getByPlaceholder('例如：本月草稿合同').fill(name);
    await drawer.locator('.n-form-item', { hasText: '数据源' }).locator('.n-base-selection').click();
    await page.getByText('销售合同', { exact: true }).last().click();

    await drawer.locator('.n-checkbox', { hasText: '合同编号' }).click();
    await drawer.locator('.n-checkbox', { hasText: '合同金额' }).click();

    await drawer.getByRole('button', { name: '添加筛选条件' }).click();
    await drawer.locator('.filter-value').locator('input').fill('E2E-CT-001');

    await drawer.getByRole('button', { name: '添加计算字段' }).click();
    await drawer.getByPlaceholder('标识，如 amount2').fill('halfAmount');
    await drawer.getByPlaceholder('显示名称').fill('半额');
    await drawer
      .getByPlaceholder('表达式，如 totalAmount / 2')
      .fill('totalAmount / 2', { force: true });

    const chained = [
      ['doubleAmount', '双倍', 'totalAmount * 2'],
      ['quadAmount', '四倍', 'doubleAmount * 2']
    ];
    for (const [key, label, expression] of chained) {
      await drawer.getByRole('button', { name: '添加计算字段' }).click();
      await drawer.locator('.computed-key').last().locator('input').fill(key);
      await drawer.locator('.computed-label').last().locator('input').fill(label);
      await drawer.locator('.computed-expression').last().locator('input').fill(expression, { force: true });
    }

    await drawer.getByRole('button', { name: '保存' }).click();
    await expect(page.getByText('保存成功').first()).toBeVisible();

    const row = page.locator('.n-data-table-tbody .n-data-table-tr', { hasText: name }).first();
    await expect(row).toBeVisible();
    await row.getByRole('button', { name: '运行' }).click();
    const runModal = page.locator('.n-modal').last();
    await expect(runModal).toContainText('E2E-CT-001');
    await expect(runModal).toContainText('半额');
    await expect(runModal).toContainText('64000');
    await expect(runModal).toContainText('双倍');
    await expect(runModal).toContainText('256000');
    await expect(runModal).toContainText('四倍');
    await expect(runModal).toContainText('512000');
    await runModal.getByRole('button', { name: 'close' }).click();

    await row.getByRole('button', { name: '删除' }).click();
    await page.getByRole('button', { name: '确认', exact: true }).last().click();
    await expect(page.getByText('已删除').first()).toBeVisible();
    await expect(page.getByText(name)).toHaveCount(0);
  } finally {
    const listed = await (await request.get(`${apiUrl}/reports/custom`, { headers })).json();
    for (const item of listed.data || []) {
      if (item.name === name) {
        await request.delete(`${apiUrl}/reports/custom/${item.id}`, { headers });
      }
    }
  }
});

test('custom report joins payment plans', async ({ page, request }) => {
  const stamp = Date.now();
  const name = `E2E关联报表${String(stamp).slice(-5)}`;
  const token = await loginApi(request, tenantUser);
  const headers = { Authorization: `Bearer ${token}` };

  try {
    await loginViaUi(page, tenantUser);
    await page.goto('/system/reports/custom');
    await page.getByRole('button', { name: '新建自定义报表' }).click();
    const drawer = page.locator('.n-drawer').last();

    await drawer.getByPlaceholder('例如：本月草稿合同').fill(name);
    await drawer.locator('.n-form-item', { hasText: '数据源' }).locator('.n-base-selection').first().click();
    await page.getByText('销售合同', { exact: true }).last().click();

    await drawer.locator('.n-form-item', { hasText: '关联数据源' }).locator('.n-base-selection').click();
    await page.getByText('收款计划', { exact: true }).last().click();

    await drawer.locator('.n-checkbox', { hasText: '合同编号' }).click();
    await drawer.locator('.n-checkbox', { hasText: '计划金额' }).click();
    await drawer.locator('.n-checkbox', { hasText: '未收金额' }).click();

    await drawer.getByRole('button', { name: '添加筛选条件' }).click();
    await drawer.locator('.filter-value').locator('input').fill('E2E-CT-001');

    await drawer.getByRole('button', { name: '保存' }).click();
    await expect(page.getByText('保存成功').first()).toBeVisible();

    const row = page.locator('.n-data-table-tbody .n-data-table-tr', { hasText: name }).first();
    await expect(row).toBeVisible();
    await row.getByRole('button', { name: '运行' }).click();
    const runModal = page.locator('.n-modal').last();
    const runRows = runModal.locator('.n-data-table-tbody .n-data-table-tr');
    await expect(runRows).toHaveCount(2);
    await expect(runModal).toContainText('未收金额');
    const rowTexts = (await runRows.allInnerTexts()).join('|');
    expect(rowTexts).toContain('60');
    expect(rowTexts).toContain('0');
    await runModal.getByRole('button', { name: 'close' }).click();

    await row.getByRole('button', { name: '删除' }).click();
    await page.getByRole('button', { name: '确认', exact: true }).last().click();
    await expect(page.getByText('已删除').first()).toBeVisible();
  } finally {
    const listed = await (await request.get(`${apiUrl}/reports/custom`, { headers })).json();
    for (const item of listed.data || []) {
      if (item.name === name) {
        await request.delete(`${apiUrl}/reports/custom/${item.id}`, { headers });
      }
    }
  }
});

test('plain user cannot see or call reports', async ({ page, request }) => {
  await loginViaUi(page, plainUser);
  await expect(page.getByText('报表中心')).toHaveCount(0);

  const token = await loginApi(request, plainUser);
  const response = await request.get(`${apiUrl}/reports/catalog`, {
    headers: { Authorization: `Bearer ${token}` }
  });
  expect((await response.json()).code).toBe('A0403');
});
