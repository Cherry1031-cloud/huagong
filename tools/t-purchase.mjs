import { open } from './cdp.mjs';

const c = await open();
const bodyText = async () => (await c.eval('document.body.innerText')).replace(/\n+/g, ' | ');

async function clickButton(text) {
  return c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()===${JSON.stringify(text)});if(!b)return 'no';b.click();return 'ok';})()`);
}

async function openSelect(index) {
  return c.eval(`(()=>{const sels=[...document.querySelectorAll('.n-modal .n-select')];const s=sels[${index}];if(!s)return 'no';s.querySelector('.n-base-selection').click();return 'ok';})()`);
}

async function pickOption(text) {
  return c.eval(`(()=>{const menus=[...document.querySelectorAll('.n-base-select-menu')];const menu=menus[menus.length-1];if(!menu)return 'no-menu';const opt=[...menu.querySelectorAll('.n-base-select-option')].find(o=>o.innerText.includes(${JSON.stringify(text)}));if(!opt)return 'no-opt:'+menu.innerText;opt.click();return opt.innerText;})()`);
}

async function typeNumber(text) {
  await c.eval(`(()=>{const n=[...document.querySelectorAll('.n-modal .n-input-number input')][0];n.focus();n.select();})()`);
  await c.send('Input.insertText', { text });
  await c.sleep(300);
  await c.send('Input.dispatchKeyEvent', { type: 'keyDown', key: 'Tab', code: 'Tab', windowsVirtualKeyCode: 9 });
  await c.send('Input.dispatchKeyEvent', { type: 'keyUp', key: 'Tab', code: 'Tab', windowsVirtualKeyCode: 9 });
  await c.sleep(400);
}

async function typeFirstInput(text) {
  await c.eval(`(()=>{const i=[...document.querySelectorAll('.n-modal input')].find(x=>x.type==='text'||x.type==='');if(!i)return 'no';i.focus();i.select();})()`);
  await c.send('Input.insertText', { text });
  await c.sleep(300);
}

async function confirmRow(prefix) {
  const clicked = await c.eval(`(()=>{const rows=[...document.querySelectorAll('tbody tr')];const row=rows.find(r=>r.innerText.includes(${JSON.stringify(prefix)}));if(!row)return 'no-row';const b=[...row.querySelectorAll('button')].find(x=>x.innerText.trim()==='确认');if(!b)return 'no-button';b.click();return 'ok';})()`);
  if (clicked !== 'ok') return clicked;
  await c.sleep(800);
  return c.eval(`(()=>{const b=[...document.querySelectorAll('.n-popconfirm__action .n-button')].find(x=>x.innerText.trim()==='确认');if(!b)return 'no-popconfirm';b.click();return 'ok';})()`);
}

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

const supplierName = 'UI供应商_' + Date.now().toString().slice(-5);

await c.go('http://localhost:9527/purchase/supplier', 6000);
console.log('SUPPLIER_PAGE', (await bodyText()).slice(0, 500));
console.log('S_OPEN', await clickButton('新增供应商'));
await c.sleep(1200);
await typeFirstInput(supplierName);
console.log('S_SAVE', await c.eval(`(()=>{const m=document.querySelector('.n-modal');const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='保存');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(3000);
console.log('S_SAVED', (await bodyText()).slice(0, 700));
await c.shot('e:/huagong/shots/purchase-supplier.png');

await c.go('http://localhost:9527/purchase/order', 6000);
console.log('ORDER_PAGE', (await bodyText()).slice(0, 500));
console.log('O_OPEN', await clickButton('新增采购订单'));
await c.sleep(1500);
console.log('O_SEL_SUPPLIER', await openSelect(0));
await c.sleep(800);
console.log('O_SUPPLIER', await pickOption(supplierName));
await c.sleep(800);
console.log('O_SEL_PRODUCT', await openSelect(1));
await c.sleep(800);
console.log('O_PRODUCT', await pickOption('库存产品'));
await c.sleep(800);
await typeNumber('3');
console.log('O_MODAL', await c.eval(`[...document.querySelectorAll('.n-modal')].map(m=>m.innerText.replace(/\\n+/g,' | ')).join(' || ')`));
console.log('O_SAVE', await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='保存');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(3500);
console.log('O_SAVED', (await bodyText()).slice(0, 800));
console.log('O_CONFIRM', await confirmRow('CG'));
await c.sleep(2500);
console.log('O_CONFIRMED', (await bodyText()).slice(0, 800));

console.log('O_RECEIVE_OPEN', await c.eval(`(()=>{const rows=[...document.querySelectorAll('tbody tr')];const row=rows.find(r=>r.innerText.includes('CG'));if(!row)return 'no-row';const b=[...row.querySelectorAll('button')].find(x=>x.innerText.trim()==='入库');if(!b)return 'no-button';b.click();return 'ok';})()`));
await c.sleep(1500);
console.log('O_RECEIVE_MODAL', await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];return m?m.innerText.replace(/\\n+/g,' | '):'no-modal';})()`));
console.log('O_SEL_WH', await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];const s=m.querySelector('.n-select .n-base-selection');if(!s)return 'no';s.click();return 'ok';})()`));
await c.sleep(800);
console.log('O_WH', await pickOption('主仓库'));
await c.sleep(500);
console.log('O_RECEIVE_SAVE', await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='确认入库');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(4000);
console.log('O_RECEIVED', (await bodyText()).slice(0, 900));
await c.shot('e:/huagong/shots/purchase-order.png');

await c.go('http://localhost:9527/inventory/stock', 6000);
console.log('STOCK_AFTER_PURCHASE', await c.eval(`[...document.querySelectorAll('tbody tr')].map(r=>r.innerText.replace(/\\n+/g,' | ')).join(' || ')`));
await c.shot('e:/huagong/shots/purchase-stock.png');

c.close();
