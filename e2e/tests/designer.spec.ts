import { expect, test } from '@playwright/test';
import type { APIRequestContext, Page } from '@playwright/test';

/**
 * Custom-field and print-template designer E2E. Requires the session E2E
 * stack plus the designer seed menus (9620/9621/9630).
 * Skipped unless E2E_DESIGNER=1.
 */
const enabled = process.env.E2E_DESIGNER === '1';
const apiUrl = process.env.E2E_API_URL || 'http://localhost:18081/api/v1';

const tenantUser = {
  userName: process.env.E2E_TENANT_USER || 'tenant_admin',
  password: process.env.E2E_TENANT_PASSWORD || 'Admin@123',
  tenantCode: process.env.E2E_TENANT_CODE || 'tenant2'
};

test.skip(!enabled, 'set E2E_DESIGNER=1 with the designer seed applied');

function auth(token: string) {
  return { Authorization: `Bearer ${token}` };
}

async function loginApi(request: APIRequestContext, user: typeof tenantUser) {
  const response = await request.post(`${apiUrl}/auth/login`, {
    data: {
      userName: user.userName,
      password: user.password,
      tenantCode: user.tenantCode
    }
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
  if (user.tenantCode) {
    await page.getByPlaceholder('租户编码（默认 default）').fill(user.tenantCode);
  }
  await page.getByRole('button', { name: '确认' }).click();
  await expect(page).toHaveURL(/\/home/, { timeout: 20_000 });
}

function formItem(modal: ReturnType<Page['locator']>, label: string) {
  return modal.locator('.n-form-item', { hasText: label }).first();
}

test('custom field appears on the customer form and persists', async ({ page, request }) => {
  const stamp = Date.now();
  const fieldKey = `e2e_${stamp}`;
  const label = `E2E扩展${String(stamp).slice(-5)}`;
  const customerName = `E2E客户${String(stamp).slice(-5)}`;
  const token = await loginApi(request, tenantUser);
  const headers = auth(token);

  const created = await (
    await request.post(`${apiUrl}/system/custom-fields`, {
      headers,
      data: {
        entityType: 'CUSTOMER',
        fieldKey,
        label,
        fieldType: 'TEXT',
        required: false,
        sort: 1
      }
    })
  ).json();
  expect(created.code, JSON.stringify(created)).toBe('0000');
  const definitionId = created.data as string;
  let templateId = '';

  try {
    await loginViaUi(page, tenantUser);
    await page.goto('/system/custom-fields');
    await expect(page.getByText(label).first()).toBeVisible();

    await page.goto('/crm/customer');
    await page.getByRole('button', { name: '新增客户' }).click();
    const modal = page.locator('.n-modal').last();
    await formItem(modal, '客户名称').locator('input').fill(customerName);
    await formItem(modal, label).locator('input').fill('HT-E2E');
    await modal.getByRole('button', { name: '保存' }).click();
    await expect(page.getByText('保存成功').first()).toBeVisible();

    const firstRow = page.locator('.n-data-table-tbody .n-data-table-tr').first();
    await expect(firstRow).toContainText(customerName);
    await firstRow.getByRole('button', { name: '编辑' }).click();
    const editModal = page.locator('.n-modal').last();
    await expect(formItem(editModal, label).locator('input')).toHaveValue('HT-E2E');
    await editModal.getByRole('button', { name: '取消' }).click();

    const printCode = `E2E-CUST-PRINT-${stamp}`;
    const template = await (
      await request.post(`${apiUrl}/system/print-templates`, {
        headers,
        data: {
          bizType: 'CUSTOMER',
          code: printCode,
          name: `E2E客户打印${String(stamp).slice(-5)}`,
          content: '<p>客户：{{name}}（{{code}}）</p>'
        }
      })
    ).json();
    expect(template.code, JSON.stringify(template)).toBe('0000');
    templateId = template.data as string;

    await firstRow.getByRole('button', { name: '打印' }).click();
    const printModal = page.locator('.n-modal').last();
    await expect(printModal).toContainText(printCode);
    const popupPromise = page.waitForEvent('popup');
    await printModal.getByRole('button', { name: '打印', exact: true }).click();
    const popup = await popupPromise;
    await expect.poll(() => popup.content()).toContain(`客户：${customerName}`);
    await popup.close();
  } finally {
    if (templateId) {
      await request.delete(`${apiUrl}/system/print-templates/${templateId}`, { headers });
    }
    await request.delete(`${apiUrl}/system/custom-fields/${definitionId}`, { headers });
  }
});

test('print template designer saves and previews', async ({ page }) => {
  const stamp = Date.now();
  const code = `E2E-PRINT-${stamp}`;
  const name = `E2E打印模板${String(stamp).slice(-5)}`;

  await loginViaUi(page, tenantUser);
  await page.goto('/system/print-templates');
  await expect(page.getByText('打印模板', { exact: true }).first()).toBeVisible();

  await page.getByRole('button', { name: '新增模板' }).click();
  const modal = page.locator('.n-modal').last();
  await formItem(modal, '模板编码').locator('input').fill(code);
  await formItem(modal, '模板名称').locator('input').fill(name);
  await expect(modal.locator('iframe').first()).toBeVisible();
  await expect(modal.locator('iframe').first()).toHaveAttribute('srcdoc', /HT-2026-001/);

  await modal.getByRole('button', { name: '保存' }).click();
  await expect(page.getByText('保存成功').first()).toBeVisible();
  await expect(page.getByText(code).first()).toBeVisible();

  const row = page.locator('.n-data-table-tbody .n-data-table-tr', { hasText: code }).first();
  await row.getByRole('button', { name: '删除' }).click();
  await page.getByRole('button', { name: '确认', exact: true }).last().click();
  await expect(page.getByText('已删除').first()).toBeVisible();
});
