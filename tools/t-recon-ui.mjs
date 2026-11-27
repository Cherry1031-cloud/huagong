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
await c.sleep(8000);
console.log('after login:', await c.eval('location.pathname'));

await c.go('http://localhost:9527/finance/invoice/recon', 6000);
console.log('page:', await c.eval('location.pathname'));
console.log('body:', (await c.eval('document.body.innerText')).slice(0, 1200).replace(/\n+/g, ' | '));
await c.shot('e:/huagong/shots/invoice-recon.png');

const rows = await c.eval(`document.querySelectorAll('.n-data-table-tbody .n-data-table-tr').length`);
console.log('rows:', rows);

c.close();
