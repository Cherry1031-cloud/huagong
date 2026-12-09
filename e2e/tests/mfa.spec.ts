import crypto from 'node:crypto';
import { expect, test } from '@playwright/test';
import type { APIRequestContext, Page } from '@playwright/test';

const API = process.env.E2E_API_URL || 'http://localhost:8080/api/v1';
const ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';

function base32Decode(value: string) {
  let buffer = 0;
  let bits = 0;
  const out: number[] = [];
  for (const ch of value.replace(/=|-|\s/g, '').toUpperCase()) {
    const idx = ALPHABET.indexOf(ch);
    if (idx < 0) throw new Error('bad secret');
    buffer = (buffer << 5) | idx;
    bits += 5;
    if (bits >= 8) {
      out.push((buffer >> (bits - 8)) & 0xff);
      bits -= 8;
    }
  }
  return Buffer.from(out);
}

function totp(secret: string) {
  const counter = Math.floor(Date.now() / 30_000);
  const buf = Buffer.alloc(8);
  buf.writeBigUInt64BE(BigInt(counter));
  const hash = crypto.createHmac('sha1', base32Decode(secret)).update(buf).digest();
  const offset = hash[hash.length - 1] & 0x0f;
  const binary =
    ((hash[offset] & 0x7f) << 24) |
    ((hash[offset + 1] & 0xff) << 16) |
    ((hash[offset + 2] & 0xff) << 8) |
    (hash[offset + 3] & 0xff);
  return String(binary % 1_000_000).padStart(6, '0');
}

async function apiLogin(request: APIRequestContext, username: string, password: string) {
  const res = await request.post(`${API}/auth/login`, { data: { userName: username, password } });
  expect(res.ok()).toBeTruthy();
  const body = await res.json();
  expect(body.code).toBe('0000');
  return body.data;
}

async function fillLogin(page: Page, username: string, password: string) {
  await page.goto('/login');
  await page.evaluate(() => localStorage.clear());
  await page.reload();
  await page.getByPlaceholder('请输入用户名').fill(username);
  await page.getByPlaceholder('请输入密码').fill(password);
  await page.getByRole('button', { name: '确认' }).click();
}

test('MFA login asks for a TOTP code', async ({ page, request }) => {
  const admin = await apiLogin(request, 'admin', 'Admin@123');
  const adminHeaders = { Authorization: `Bearer ${admin.token}` };

  const rolesRes = await request.get(`${API}/system/roles/all`, { headers: adminHeaders });
  const roles = (await rolesRes.json()).data as Array<{ id: string; code: string }>;
  const superRole = roles.find(role => role.code === 'R_SUPER');
  expect(superRole).toBeTruthy();

  const username = `e2emfa${String(Date.now()).slice(-8)}`;
  const password = 'E2e@12345';
  const createRes = await request.post(`${API}/system/users`, {
    headers: adminHeaders,
    data: { username, password, realName: 'E2E MFA', status: 1 }
  });
  const createBody = await createRes.json();
  expect(createBody.code).toBe('0000');
  const userId = createBody.data as string;
  const assignRes = await request.put(`${API}/system/roles/users/${userId}`, {
    headers: adminHeaders,
    data: { roleIds: [superRole!.id] }
  });
  expect((await assignRes.json()).code).toBe('0000');

  try {
    const userLogin = await apiLogin(request, username, password);
    const userHeaders = { Authorization: `Bearer ${userLogin.token}` };
    const setupRes = await request.post(`${API}/auth/mfa/setup`, { headers: userHeaders });
    const setup = await setupRes.json();
    expect(setup.code).toBe('0000');
    const secret = setup.data.secret as string;

    const enableRes = await request.post(`${API}/auth/mfa/enable`, {
      headers: userHeaders,
      data: { code: totp(secret), password }
    });
    expect((await enableRes.json()).code).toBe('0000');

    await fillLogin(page, username, password);
    await expect(page.getByText('该账号已启用两步验证')).toBeVisible({ timeout: 20_000 });
    await page.getByPlaceholder('6 位动态码 / XXXX-XXXX 恢复码').fill(totp(secret));
    await page.getByRole('button', { name: '验证并登录' }).click();
    await expect(page).toHaveURL(/\/home/, { timeout: 20_000 });

    const disableRes = await request.post(`${API}/auth/mfa/disable`, {
      headers: userHeaders,
      data: { password, code: totp(secret) }
    });
    expect((await disableRes.json()).code).toBe('0000');
  } finally {
    await request.delete(`${API}/system/users/${userId}`, { headers: adminHeaders });
  }
});
