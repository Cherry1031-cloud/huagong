import { open } from './cdp.mjs';

const API = 'http://localhost:8080/api/v1';

async function api(path, options = {}) {
  const response = await fetch(API + path, options);
  const json = await response.json();
  if (json.code !== '0000') throw new Error(`${path}: ${json.code} ${json.msg}`);
  return json.data;
}

const login = await api('/auth/login', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ userName: 'admin', password: 'Admin@123' })
});
const headers = { 'Content-Type': 'application/json', Authorization: `Bearer ${login.token}` };
const products = await api('/inventory/products?keyword=' + encodeURIComponent('库存产品'), { headers });
const product = products.records[0];
const warehouses = await api('/inventory/warehouses', { headers });
const mainWarehouse = warehouses.records.find(item => item.name === '主仓库');

const expiry = new Date(Date.now() + 10 * 86400000).toISOString().slice(0, 10);
const stockIn = await api('/inventory/stock-ins', {
  method: 'POST',
  headers,
  body: JSON.stringify({
    warehouseId: mainWarehouse.id,
    items: [{ productId: product.id, batchNo: 'EXP-01', expiryDate: expiry, quantity: 6 }]
  })
});
await api(`/inventory/stock-ins/${stockIn}/confirm`, { method: 'POST', headers });
console.log('SEED', product.name, 'EXP-01', expiry);

const c = await open();
const bodyText = async () => (await c.eval('document.body.innerText')).replace(/\n+/g, ' | ');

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

async function typeBatch(text) {
  const focused = await c.eval(`(()=>{const i=[...document.querySelectorAll('.n-modal input')].find(x=>x.placeholder&&x.placeholder.includes('批号'));if(!i)return 'no';i.focus();i.select();return 'ok';})()`);
  if (focused !== 'ok') return focused;
  await c.send('Input.insertText', { text });
  await c.sleep(400);
  return 'ok';
}

async function clickButton(text) {
  return c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()===${JSON.stringify(text)});if(!b)return 'no';b.click();return 'ok';})()`);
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

// 入库带批次
await c.go('http://localhost:9527/inventory/stock-in', 6000);
console.log('IN_OPEN', await clickButton('新增入库单'));
await c.sleep(1500);
console.log('IN_SEL_WH', await openSelect(0));
await c.sleep(800);
console.log('IN_WH', await pickOption('主仓库'));
await c.sleep(800);
console.log('IN_SEL_PRODUCT', await openSelect(1));
await c.sleep(800);
console.log('IN_PRODUCT', await pickOption('库存产品'));
await c.sleep(800);
await typeNumber('4');
console.log('IN_BATCH', await typeBatch('BUI-01'));
console.log('IN_MODAL', await c.eval(`document.querySelector('.n-modal')?.innerText.replace(/\\n+/g,' | ')`));
console.log('IN_SAVE', await c.eval(`(()=>{const m=document.querySelector('.n-modal');const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='保存');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(3500);
console.log('IN_SAVED', (await bodyText()).slice(0, 800));
console.log('IN_CONFIRM', await confirmRow('RK'));
await c.sleep(3000);
await c.shot('e:/huagong/shots/batch-stock-in.png');

// 出库批次（FEFO）
await c.go('http://localhost:9527/inventory/stock-out', 6000);
console.log('OUT_OPEN', await clickButton('新增出库单'));
await c.sleep(1500);
console.log('OUT_SEL_WH', await openSelect(0));
await c.sleep(800);
console.log('OUT_WH', await pickOption('主仓库'));
await c.sleep(800);
console.log('OUT_SEL_PRODUCT', await openSelect(1));
await c.sleep(800);
console.log('OUT_PRODUCT', await pickOption('库存产品'));
await c.sleep(1500);
console.log('OUT_MODAL', await c.eval(`document.querySelector('.n-modal')?.innerText.replace(/\\n+/g,' | ')`));
console.log('OUT_BATCH_SELECT', await c.eval(`(()=>{const sels=[...document.querySelectorAll('.n-modal .n-select')];if(sels.length<3)return 'only '+sels.length;return sels[2].innerText.trim();})()`));
await typeNumber('2');
console.log('OUT_SAVE', await c.eval(`(()=>{const m=document.querySelector('.n-modal');const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='保存');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(3500);
console.log('OUT_SAVED', (await bodyText()).slice(0, 800));
console.log('OUT_CONFIRM', await confirmRow('CK'));
await c.sleep(3000);
console.log('OUT_DONE', (await bodyText()).slice(0, 800));
await c.shot('e:/huagong/shots/batch-stock-out.png');

// 批次库存
await c.go('http://localhost:9527/inventory/batch', 6000);
console.log('BATCH_PAGE', (await bodyText()).slice(0, 1200));
await c.shot('e:/huagong/shots/batch-list.png');

c.close();
