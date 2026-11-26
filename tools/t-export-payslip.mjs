import fs from 'fs';
import { open } from './cdp.mjs';

const downloadDir = 'E:\\huagong\\tmp-downloads';
fs.rmSync(downloadDir, { recursive: true, force: true });
fs.mkdirSync(downloadDir, { recursive: true });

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

await c.go('http://localhost:9527/performance/payroll', 6000);
console.log('PAYROLL_PAGE', (await bodyText()).slice(0, 900));
console.log('PRINT_CLICK', await c.eval(`(()=>{const row=document.querySelector('tbody tr');if(!row)return 'no-row';const b=[...row.querySelectorAll('button')].find(x=>x.innerText.trim()==='打印');if(!b)return 'no-button';b.click();return 'ok';})()`));
await c.sleep(2500);
console.log('PAYSLIP', (await c.eval(`document.querySelector('.n-modal')?.innerText.replace(/\\n+/g,' | ')`)).slice(0, 900));
await c.shot('e:/huagong/shots/payslip.png');
console.log('CLOSE', await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='关闭');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(500);

await c.go('http://localhost:9527/purchase/supplier', 6000);
await c.send('Browser.setDownloadBehavior', {
  behavior: 'allow',
  downloadPath: downloadDir,
  eventsEnabled: true
});
console.log('EXPORT_CLICK', await c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='导出');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(3000);
console.log('DOWNLOADS', fs.readdirSync(downloadDir).join(', '));
await c.shot('e:/huagong/shots/export-buttons.png');

c.close();
