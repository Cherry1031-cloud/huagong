import { open } from './cdp.mjs';

const c = await open();

const bodyText = async () => (await c.eval('document.body.innerText')).replace(/\n+/g, ' | ');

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
await c.sleep(8000);

await c.go('http://localhost:9527/inventory/stock-in', 6000);
console.log('IN_URL', await c.eval('location.href'));
console.log('IN_TEXT', (await bodyText()).slice(0, 700));
await c.shot('e:/huagong/shots/stock-in.png');

console.log(
  'OPEN',
  await c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='新增入库单');if(!b)return 'no';b.click();return 'ok';})()`)
);
await c.sleep(1200);
console.log('MODAL', await c.eval(`document.querySelector('.n-modal')?.innerText.slice(0,160)`));

console.log(
  'SEL1',
  await c.eval(`(()=>{const sels=[...document.querySelectorAll('.n-modal .n-select')];if(sels.length<2)return 'only '+sels.length;sels[0].querySelector('.n-base-selection').click();return 'ok';})()`)
);
await c.sleep(600);
console.log(
  'OPT1',
  await c.eval(`(()=>{const opts=[...document.querySelectorAll('.n-base-select-option')];if(!opts.length)return 'none';opts[opts.length-1].click();return opts[opts.length-1].innerText;})()`)
);
await c.sleep(1200);

console.log(
  'SEL2',
  await c.eval(`(()=>{const sels=[...document.querySelectorAll('.n-modal .n-select')];sels[1].querySelector('.n-base-selection').click();return 'ok';})()`)
);
await c.sleep(600);
console.log(
  'OPT2',
  await c.eval(`(()=>{const opts=[...document.querySelectorAll('.n-base-select-option')];if(!opts.length)return 'none';opts[opts.length-1].click();return opts[opts.length-1].innerText;})()`)
);
await c.sleep(800);

console.log(
  'QTY',
  await c.eval(`(()=>{const nums=[...document.querySelectorAll('.n-modal .n-input-number input')];if(!nums.length)return 'none';nums[0].focus();nums[0].select();return nums.length;})()`)
);
await c.send('Input.insertText', { text: '5' });
await c.sleep(300);
await c.send('Input.dispatchKeyEvent', { type: 'keyDown', key: 'Tab', code: 'Tab', windowsVirtualKeyCode: 9 });
await c.send('Input.dispatchKeyEvent', { type: 'keyUp', key: 'Tab', code: 'Tab', windowsVirtualKeyCode: 9 });
await c.sleep(500);
await c.shot('e:/huagong/shots/stock-in-modal.png');

console.log(
  'SAVE',
  await c.eval(`(()=>{const m=document.querySelector('.n-modal');const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='保存');if(!b)return 'no';b.click();return 'ok';})()`)
);
await c.sleep(4000);
console.log('AFTER_SAVE', (await bodyText()).slice(0, 900));
await c.shot('e:/huagong/shots/stock-in-saved.png');

console.log(
  'CLICK_CONFIRM',
  await c.eval(`(()=>{const rows=[...document.querySelectorAll('tbody tr')];const row=rows.find(r=>r.innerText.includes('RK'));if(!row)return 'no-row';const b=[...row.querySelectorAll('button')].find(x=>x.innerText.trim()==='确认');if(!b)return 'no-button';b.click();return 'ok';})()`)
);
await c.sleep(800);
console.log(
  'POPCONFIRM',
  await c.eval(`(()=>{const b=[...document.querySelectorAll('.n-popconfirm__action .n-button')].find(x=>x.innerText.trim()==='确认');if(!b)return 'no-popconfirm';b.click();return b.innerText;})()`)
);
await c.sleep(3000);
console.log('AFTER_CONFIRM', (await bodyText()).slice(0, 900));
await c.shot('e:/huagong/shots/stock-in-confirmed.png');

await c.go('http://localhost:9527/inventory/stock', 6000);
console.log('STOCK_URL', await c.eval('location.href'));
console.log('STOCK_TEXT', (await bodyText()).slice(0, 900));
await c.shot('e:/huagong/shots/stock-balance.png');

console.log(
  'OPEN_TX',
  await c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='库存流水');if(!b)return 'no';b.click();return 'ok';})()`)
);
await c.sleep(2500);
console.log('TX_TEXT', (await bodyText()).slice(0, 900));
await c.shot('e:/huagong/shots/stock-transactions.png');

await c.go('http://localhost:9527/inventory/stock-out', 6000);
console.log('OUT_TEXT', (await bodyText()).slice(0, 700));

// 出库：新增数量 2 并确认
console.log(
  'OUT_OPEN',
  await c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='新增出库单');if(!b)return 'no';b.click();return 'ok';})()`)
);
await c.sleep(1500);
console.log(
  'OUT_SEL',
  await c.eval(`(()=>{const sels=[...document.querySelectorAll('.n-modal .n-select')];sels[1].querySelector('.n-base-selection').click();return 'ok';})()`)
);
await c.sleep(1200);
console.log(
  'OUT_OPT',
  await c.eval(`(()=>{const opts=[...document.querySelectorAll('.n-base-select-option')];if(!opts.length)return 'none';opts[opts.length-1].click();return opts[opts.length-1].innerText;})()`)
);
await c.sleep(800);
await c.eval(`(()=>{const n=[...document.querySelectorAll('.n-modal .n-input-number input')][0];n.focus();n.select();})()`);
await c.send('Input.insertText', { text: '2' });
await c.sleep(300);
await c.send('Input.dispatchKeyEvent', { type: 'keyDown', key: 'Tab', code: 'Tab', windowsVirtualKeyCode: 9 });
await c.send('Input.dispatchKeyEvent', { type: 'keyUp', key: 'Tab', code: 'Tab', windowsVirtualKeyCode: 9 });
await c.sleep(500);
console.log(
  'OUT_SAVE',
  await c.eval(`(()=>{const m=document.querySelector('.n-modal');const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='保存');if(!b)return 'no';b.click();return 'ok';})()`)
);
await c.sleep(3500);
console.log('OUT_SAVED', (await bodyText()).slice(0, 900));

console.log(
  'OUT_CONFIRM',
  await c.eval(`(()=>{const rows=[...document.querySelectorAll('tbody tr')];const row=rows.find(r=>r.innerText.includes('CK'));if(!row)return 'no-row';const b=[...row.querySelectorAll('button')].find(x=>x.innerText.trim()==='确认');if(!b)return 'no-button';b.click();return 'ok';})()`)
);
await c.sleep(800);
console.log(
  'OUT_POP',
  await c.eval(`(()=>{const b=[...document.querySelectorAll('.n-popconfirm__action .n-button')].find(x=>x.innerText.trim()==='确认');if(!b)return 'no-popconfirm';b.click();return 'ok';})()`)
);
await c.sleep(3000);
console.log('OUT_CONFIRMED', (await bodyText()).slice(0, 900));
await c.shot('e:/huagong/shots/stock-out.png');

await c.go('http://localhost:9527/inventory/stock', 6000);
console.log('STOCK_AFTER_OUT', await c.eval(`[...document.querySelectorAll('tbody tr')].map(r=>r.innerText.replace(/\\n+/g,' | ')).join(' || ')`));
await c.shot('e:/huagong/shots/stock-balance-after-out.png');

c.close();
