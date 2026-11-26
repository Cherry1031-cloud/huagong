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

await c.go('http://localhost:9527/sales/contract', 6000);
console.log('CONTRACT_PAGE', (await bodyText()).slice(0, 700));
console.log('PRINT_CLICK', await c.eval(`(()=>{const rows=[...document.querySelectorAll('tbody tr')];if(!rows.length)return 'no-row';const b=[...rows[0].querySelectorAll('button')].find(x=>x.innerText.trim()==='打印');if(!b)return 'no-button';b.click();return 'ok';})()`));
await c.sleep(3000);
console.log('PRINT_MODAL', (await c.eval(`document.querySelector('.n-modal')?.innerText.replace(/\\n+/g,' | ')`)).slice(0, 900));
await c.shot('e:/huagong/shots/print-contract.png');

await c.send('Emulation.setEmulatedMedia', { media: 'print' });
await c.sleep(600);
await c.shot('e:/huagong/shots/print-contract-preview.png');
await c.send('Emulation.setEmulatedMedia', { media: 'screen' });
await c.sleep(300);

console.log('CLOSE', await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='关闭');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(800);

await c.go('http://localhost:9527/inventory/stock-in', 6000);
console.log('STOCK_PAGE', (await bodyText()).slice(0, 500));
console.log('STOCK_PRINT', await c.eval(`(()=>{const rows=[...document.querySelectorAll('tbody tr')];if(!rows.length)return 'no-row';const b=[...rows[0].querySelectorAll('button')].find(x=>x.innerText.trim()==='打印');if(!b)return 'no-button';b.click();return 'ok';})()`));
await c.sleep(3000);
console.log('STOCK_PRINT_MODAL', (await c.eval(`document.querySelector('.n-modal')?.innerText.replace(/\\n+/g,' | ')`)).slice(0, 900));
await c.shot('e:/huagong/shots/print-stock-in.png');

c.close();
