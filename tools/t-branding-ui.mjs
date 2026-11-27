import { open } from './cdp.mjs';

const c = await open();

await c.go('http://localhost:9527/login', 5000);
await c.eval('localStorage.clear()');
await c.go('http://localhost:9527/login', 6000);

const filled = await c.eval(`(() => {
  const set = (el, v) => {
    const s = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
    s.call(el, v);
    el.dispatchEvent(new Event('input', { bubbles: true }));
  };
  const inputs = [...document.querySelectorAll('input')];
  const user = inputs.find(i => (i.placeholder || '').includes('用户名'));
  const pwd = inputs.find(i => i.type === 'password');
  const tenant = inputs.find(i => (i.placeholder || '').includes('租户编码'));
  if (!user || !pwd || !tenant) return 'missing';
  set(user, 'admin');
  set(pwd, 'Admin@123');
  set(tenant, 'acmeui');
  return 'ok';
})()`);
console.log('fill:', filled);

await c.eval(`(() => {
  const tenant = [...document.querySelectorAll('input')].find(i => (i.placeholder || '').includes('租户编码'));
  tenant?.focus();
  tenant?.blur();
  return 'blurred';
})()`);
await c.sleep(2000);
console.log('login title:', await c.eval('document.title'));
console.log('login brand:', await c.eval(`document.body.innerText.includes('Acme 化工')`));
console.log('login logo:', await c.eval(`document.querySelector('.app-logo img')?.getAttribute('src') || 'none'`));
await c.shot('e:/huagong/shots/tenant-brand-login-page.png');

await c.eval(`[...document.querySelectorAll('button')].find(b => b.innerText.trim() === '确认')?.click()`);
await c.sleep(7000);
console.log('path:', await c.eval('location.pathname'));
console.log('title:', await c.eval('document.title'));
console.log('brand text:', await c.eval(`document.body.innerText.includes('Acme 化工')`));
console.log('logo:', await c.eval(`document.querySelector('.app-logo img')?.getAttribute('src') || 'none'`));
if ((await c.eval('location.pathname')) !== '/login') {
  await c.shot('e:/huagong/shots/tenant-brand-home.png');
}

c.close();
