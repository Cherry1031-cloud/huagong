import { open } from './cdp.mjs';
const c = await open();
await c.go('http://localhost:9527/login', 3000);
await c.eval('localStorage.clear()');
await c.go('http://localhost:9527/login', 5000);
await c.eval(`(()=>{
  const set=(el,v)=>{const s=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;s.call(el,v);el.dispatchEvent(new Event('input',{bubbles:true}));};
  const inputs=[...document.querySelectorAll('input')];
  set(inputs.find(i=>i.type==='text'||i.type===''),'admin');
  set(inputs.find(i=>i.type==='password'),'Admin@123');
  [...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='确认').click();
})()`);
await c.sleep(9000);
console.log('HOME', (await c.eval('document.body.innerText')).slice(0, 700).replace(/\n+/g, ' | '));
await c.shot('e:/huagong/shots/home-dashboard.png');

await c.go('http://localhost:9527/crm/customer', 6000);
const exported = await c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='导出');if(!b)return 'no';b.click();return 'ok';})()`);
console.log('EXPORT_CLICK', exported);
await c.sleep(2000);
console.log('HAS_EXPORT_MSG', await c.eval(`document.body.innerText.includes('导出已开始')`));
await c.shot('e:/huagong/shots/crm-customer-export.png');

await c.go('http://localhost:9527/sales/contract', 6000);
await c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='详情');b.click();})()`);
await c.sleep(2500);
console.log('HAS_CUSTOMER_INFO', await c.eval(`document.body.innerText.includes('客户电话') && document.body.innerText.includes('客户地址')`));
await c.shot('e:/huagong/shots/sales-contract-360.png');
c.close();
