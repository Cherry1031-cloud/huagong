import crypto from 'node:crypto';
import { open } from './cdp.mjs';

const ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';

function base32Decode(value) {
  let buffer = 0;
  let bits = 0;
  const out = [];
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

function totp(secret) {
  const counter = Math.floor(Date.now() / 30000);
  const buf = Buffer.alloc(8);
  buf.writeBigUInt64BE(BigInt(counter));
  const hash = crypto.createHmac('sha1', base32Decode(secret)).update(buf).digest();
  const offset = hash[hash.length - 1] & 0x0f;
  const binary =
    ((hash[offset] & 0x7f) << 24) |
    ((hash[offset + 1] & 0xff) << 16) |
    ((hash[offset + 2] & 0xff) << 8) |
    (hash[offset + 3] & 0xff);
  return String(binary % 1000000).padStart(6, '0');
}

const c = await open();

const fill = (selector, value) => `(() => {
  const set = (el, v) => {
    const s = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
    s.call(el, v);
    el.dispatchEvent(new Event('input', { bubbles: true }));
  };
  const el = ${selector};
  if (!el) return 'missing';
  set(el, ${JSON.stringify(value)});
  return 'ok';
})()`;

const clickButton = (text, scope = 'document') => `(() => {
  const nodes = [...${scope}.querySelectorAll('button')];
  const btn = nodes.find(b => b.innerText.trim() === ${JSON.stringify(text)});
  if (!btn) return 'missing';
  btn.click();
  return 'clicked';
})()`;

async function login(user, pwd) {
  await c.go('http://localhost:9527/login', 5000);
  await c.sleep(2000);
  await c.eval(fill(`document.querySelector('input[type="text"], input:not([type])')`, user));
  await c.eval(fill(`document.querySelector('input[type="password"]')`, pwd));
  console.log('login click:', await c.eval(clickButton('确认')));
  await c.sleep(7000);
  console.log('after login:', await c.eval('location.pathname'));
}

await c.go('http://localhost:9527/login', 5000);
await c.eval('localStorage.clear()');
await login('admin', 'Admin@123');

await c.go('http://localhost:9527/user-center', 6000);
console.log('center loaded:', await c.eval('location.pathname'));
await c.shot('e:/huagong/shots/mfa-user-center.png');

console.log('start setup:', await c.eval(clickButton('启用两步验证')));
await c.sleep(2500);
await c.shot('e:/huagong/shots/mfa-setup.png');

const secret = await c.eval(`(() => {
  const codes = [...document.querySelectorAll('.n-modal code')].map(e => e.innerText.trim());
  return codes.find(t => /^[A-Z2-7]{16,}$/.test(t)) || '';
})()`);
console.log('secret length:', secret.length);
if (!secret) throw new Error('secret not found');

const code = totp(secret);
console.log('code:', code);
console.log('fill setup:', await c.eval(`(() => {
  const modal = document.querySelector('.n-modal');
  const inputs = [...modal.querySelectorAll('input')];
  const set = (el, v) => {
    const s = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
    s.call(el, v);
    el.dispatchEvent(new Event('input', { bubbles: true }));
  };
  inputs.forEach((el, i) => {
    set(el, i === 0 ? ${JSON.stringify(code)} : 'Admin@123');
  });
  return inputs.length;
})()`));
console.log('enable click:', await c.eval(clickButton('确认启用', `document.querySelector('.n-modal')`)));
await c.sleep(3000);
console.log('recovery modal:', (await c.eval('document.body.innerText')).includes('恢复码'));
await c.shot('e:/huagong/shots/mfa-recovery.png');
console.log('close recovery:', await c.eval(clickButton('我已保存', `document.querySelector('.n-modal')`)));
await c.sleep(1000);

// second login: should stop at the MFA step
await c.eval('localStorage.clear()');
await login('admin', 'Admin@123');
await c.shot('e:/huagong/shots/mfa-login-step.png');
console.log('mfa step text:', await c.eval('document.body.innerText.includes("两步验证")'));

const code2 = totp(secret);
console.log('fill mfa:', await c.eval(`(() => {
  const el = [...document.querySelectorAll('input')].find(i => (i.placeholder || '').includes('动态码'));
  if (!el) return 'missing';
  const s = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
  s.call(el, ${JSON.stringify(code2)});
  el.dispatchEvent(new Event('input', { bubbles: true }));
  return 'ok';
})()`));
console.log('verify click:', await c.eval(clickButton('验证并登录')));
await c.sleep(8000);
console.log('after mfa login:', await c.eval('location.pathname'));
await c.shot('e:/huagong/shots/mfa-login-success.png');

// disable 2FA again so the dev admin stays password-only
await c.go('http://localhost:9527/user-center', 6000);
console.log('open disable:', await c.eval(clickButton('关闭两步验证')));
await c.sleep(1500);
console.log('fill disable:', await c.eval(`(() => {
  const modal = document.querySelector('.n-modal');
  const inputs = [...modal.querySelectorAll('input')];
  const set = (el, v) => {
    const s = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
    s.call(el, v);
    el.dispatchEvent(new Event('input', { bubbles: true }));
  };
  inputs.forEach((el, i) => set(el, i === 0 ? 'Admin@123' : ${JSON.stringify(totp(secret))}));
  return inputs.length;
})()`));
console.log('disable click:', await c.eval(clickButton('确认关闭', `document.querySelector('.n-modal')`)));
await c.sleep(2500);
console.log('disabled:', await c.eval('document.body.innerText.includes("未启用")'));

c.close();
