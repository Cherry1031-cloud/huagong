import { expect, test } from '@playwright/test';
import type { APIRequestContext, Page } from '@playwright/test';

/**
 * Contract/purchase custom-field forms and designer template printing.
 * Requires the session E2E stack plus seed menus 9650/9660 and contract 9801.
 * Skipped unless E2E_DOCUMENT_DESIGNER=1.
 */
const enabled = process.env.E2E_DOCUMENT_DESIGNER === '1';
const apiUrl = process.env.E2E_API_URL || 'http://localhost:18081/api/v1';

const tenantUser = {
  userName: process.env.E2E_TENANT_USER || 'tenant_admin',
  password: process.env.E2E_TENANT_PASSWORD || 'Admin@123',
  tenantCode: process.env.E2E_TENANT_CODE || 'tenant2'
};

test.skip(!enabled, 'set E2E_DOCUMENT_DESIGNER=1 with the document seed applied');

function auth(token: string) {
  return { Authorization: `Bearer ${token}` };
}

async function loginApi(request: APIRequestContext) {
  const response = await request.post(`${apiUrl}/auth/login`, {
    data: {
      userName: tenantUser.userName,
      password: tenantUser.password,
      tenantCode: tenantUser.tenantCode
    }
  });
  const body = await response.json();
  expect(body.code, JSON.stringify(body)).toBe('0000');
  return body.data.token as string;
}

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

function formItem(modal: ReturnType<Page['locator']>, label: string) {
  return modal.locator('.n-form-item', { hasText: label }).first();
}

async function createField(request: APIRequestContext, token: string, entityType: string, suffix: string) {
  const fieldKey = `doc_${entityType.toLowerCase()}_${suffix}`;
  const label = `E2E${entityType}字段${suffix}`;
  const response = await (
    await request.post(`${apiUrl}/system/custom-fields`, {
      headers: auth(token),
      data: { entityType, fieldKey, label, fieldType: 'TEXT', required: false, sort: 1 }
    })
  ).json();
  expect(response.code, JSON.stringify(response)).toBe('0000');
  return { id: response.data as string, label };
}

test('contract form renders custom fields and prints with a template', async ({ page, request }) => {
  const suffix = String(Date.now()).slice(-6);
  const token = await loginApi(request);
  const field = await createField(request, token, 'CONTRACT', suffix);
  let templateId = '';

  try {
    await loginViaUi(page);
    await page.goto('/sales/contract');
    await page.getByRole('button', { name: '新增合同' }).click();
    const modal = page.locator('.n-modal').last();
    await expect(formItem(modal, field.label).locator('input')).toBeVisible();
    await modal.getByRole('button', { name: '取消' }).click();

    const template = await (
      await request.post(`${apiUrl}/system/print-templates`, {
        headers: auth(token),
        data: {
          bizType: 'CONTRACT',
          code: `E2E-CT-TPL-${suffix}`,
          name: `E2E合同模板${suffix}`,
          content: '<p>合同：{{code}} / 客户：{{customerName}} / 金额：{{totalAmount}}</p>'
        }
      })
    ).json();
    expect(template.code, JSON.stringify(template)).toBe('0000');
    templateId = template.data as string;

    await page.reload();
    await page.getByPlaceholder('合同编号 / 主题').fill('E2E-CT-001');
    await page.getByRole('button', { name: '查询' }).click();
    const row = page.locator('.n-data-table-tbody .n-data-table-tr', { hasText: 'E2E-CT-001' }).first();
    await expect(row).toBeVisible();
    await row.getByRole('button', { name: '模板打印' }).click();
    const printModal = page.locator('.n-modal').last();
    await expect(printModal).toContainText('E2E合同模板');
    const popupPromise = page.waitForEvent('popup');
    await printModal.getByRole('button', { name: '打印', exact: true }).click();
    const popup = await popupPromise;
    await expect.poll(() => popup.content()).toContain('合同：E2E-CT-001');
    await popup.close();
  } finally {
    if (templateId) {
      await request.delete(`${apiUrl}/system/print-templates/${templateId}`, { headers: auth(token) });
    }
    await request.delete(`${apiUrl}/system/custom-fields/${field.id}`, { headers: auth(token) });
  }
});

test('purchase order form renders custom fields', async ({ page, request }) => {
  const suffix = String(Date.now()).slice(-6);
  const token = await loginApi(request);
  const field = await createField(request, token, 'PURCHASE_ORDER', suffix);

  try {
    await loginViaUi(page);
    await page.goto('/purchase/order');
    await page.getByRole('button', { name: '新增采购订单' }).click();
    const modal = page.locator('.n-modal').last();
    await expect(formItem(modal, field.label).locator('input')).toBeVisible();
    await modal.getByRole('button', { name: '取消' }).click();
  } finally {
    await request.delete(`${apiUrl}/system/custom-fields/${field.id}`, { headers: auth(token) });
  }
});
