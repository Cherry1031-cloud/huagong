import { open } from './cdp.mjs';

const c = await open();
const bodyText = async () => (await c.eval('document.body.innerText')).replace(/\n+/g, ' | ');

await c.go('http://localhost:9527/login', 3000);
await c.eval('localStorage.clear()');
await c.go('http://localhost:9527/login', 5000);
await c.eval(`(()=>{
  const set=(el,v)=>{if(!el)return;const s=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;s.call(el,v);el.dispatchEvent(new Event('input',{bubbles:true}));};
  const inputs=[...document.querySelectorAll('input')];
  set(inputs.find(i=>i.type==='text'||i.type===''),'admin');
  set(inputs.find(i=>i.type==='password'),'Admin@123');
  [...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='确认').click();
})()`);
await c.sleep(8000);

await c.go('http://localhost:9527/inventory/stock', 6000);
console.log('STOCK_PAGE', (await bodyText()).slice(0, 1200));
await c.shot('e:/huagong/shots/inventory-costing.png');

await c.go('http://localhost:9527/finance/period', 6000);
console.log('PERIOD_PAGE', (await bodyText()).slice(0, 700));

console.log('SET_PERIOD', await c.eval(`(()=>{const i=document.querySelector('input[placeholder="YYYY-MM"]');if(!i)return 'no';i.focus();i.select();return 'ok';})()`));
await c.send('Input.insertText', { text: '2027-06' });
await c.sleep(300);
console.log('CLOSE', await c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='月结');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(3000);
console.log('AFTER_CLOSE', (await bodyText()).slice(0, 900));
await c.shot('e:/huagong/shots/period-close.png');

console.log('REOPEN', await c.eval(`(()=>{const rows=[...document.querySelectorAll('tbody tr')];const row=rows.find(r=>r.innerText.includes('2027-06'));if(!row)return 'no-row';const b=[...row.querySelectorAll('button')].find(x=>x.innerText.trim()==='反月结');if(!b)return 'no-button';b.click();return 'ok';})()`));
await c.sleep(800);
console.log('POP', await c.eval(`(()=>{const b=[...document.querySelectorAll('.n-popconfirm__action .n-button')].find(x=>x.innerText.trim()==='确认');if(!b)return 'no-popconfirm';b.click();return 'ok';})()`));
await c.sleep(2500);
console.log('AFTER_REOPEN', (await bodyText()).slice(0, 900));

c.close();
