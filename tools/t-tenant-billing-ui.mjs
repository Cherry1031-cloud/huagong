import { open } from './cdp.mjs';

const c = await open();
await c.go('http://localhost:9527/login', 5000);
await c.eval('localStorage.clear()');
await c.go('http://localhost:9527/login', 6000);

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

await c.eval(fill(`document.querySelector('input[type="text"], input:not([type])')`, 'admin'));
await c.eval(fill(`document.querySelector('input[type="password"]')`, 'Admin@123'));
await c.eval(`[...document.querySelectorAll('button')].find(b => b.innerText.trim() === '确认')?.click()`);
await c.sleep(7000);

await c.go('http://localhost:9527/system/tenant', 6000);
const clicked = await c.eval(`(() => {
  const row = document.querySelector('.n-data-table-tbody .n-data-table-tr');
  if (!row) return 'no row';
  const btn = [...row.querySelectorAll('button')].find(b => b.innerText.trim() === '账单');
  if (!btn) return 'no button';
  btn.click();
  return 'clicked';
})()`);
console.log('billing:', clicked);
await c.sleep(2500);
console.log('modal:', (await c.eval('document.body.innerText')).includes('生成账单'));
await c.shot('e:/huagong/shots/tenant-billing.png');
c.close();
