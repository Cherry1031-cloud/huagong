import { open } from './cdp.mjs';
const c = await open();
await c.go('http://localhost:9527/crm/customer', 6000);
const clicked = await c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='详情');if(!b)return 'no';b.click();return 'ok';})()`);
console.log('CLICK', clicked);
await c.sleep(2000);
console.log((await c.eval('document.body.innerText')).slice(-900).replace(/\n+/g, ' | '));
await c.shot('e:/huagong/shots/crm-customer-detail.png');
c.close();
