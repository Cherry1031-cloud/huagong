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

await c.go('http://localhost:9527/approval/center', 6000);
console.log('CENTER', (await bodyText()).slice(0, 1000));
await c.shot('e:/huagong/shots/approval-center.png');

console.log('APPROVE_OPEN', await c.eval(`(()=>{const rows=[...document.querySelectorAll('tbody tr')];const row=rows.find(r=>r.innerText.includes('CG000003'));if(!row)return 'no-row';const b=[...row.querySelectorAll('button')].find(x=>x.innerText.trim()==='通过');if(!b)return 'no-button';b.click();return 'ok';})()`));
await c.sleep(1200);
console.log('MODAL', await c.eval(`document.querySelector('.n-modal')?.innerText.replace(/\\n+/g,' | ')`));
console.log('CONFIRM', await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='确认通过');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(3000);
console.log('AFTER', (await bodyText()).slice(0, 1000));
await c.shot('e:/huagong/shots/approval-approved.png');

await c.go('http://localhost:9527/approval/flow', 6000);
console.log('FLOW_PAGE', (await bodyText()).slice(0, 800));
await c.shot('e:/huagong/shots/approval-flow.png');

await c.go('http://localhost:9527/purchase/order', 6000);
console.log('ORDER_PAGE', (await bodyText()).slice(0, 700));

c.close();
