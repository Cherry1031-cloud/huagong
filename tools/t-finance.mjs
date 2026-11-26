import { open } from './cdp.mjs';

const API = 'http://localhost:8080/api/v1';
const auth = await (await fetch(`${API}/auth/login`, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ userName: 'admin', password: 'Admin@123' })
})).json();
const token = auth.data.token;
const headers = { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` };

async function api(path, options = {}) {
  const response = await fetch(API + path, { ...options, headers: { ...headers, ...(options.headers || {}) } });
  const json = await response.json();
  if (json.code !== '0000') throw new Error(`${path}: ${json.code} ${json.msg}`);
  return json.data;
}

const suffix = Date.now().toString().slice(-6);
const supplierId = await api('/purchase/suppliers', {
  method: 'POST',
  body: JSON.stringify({ name: `财务UI供应商_${suffix}`, status: 1 })
});
const productId = await api('/inventory/products', {
  method: 'POST',
  body: JSON.stringify({ name: `财务UI产品_${suffix}`, unit: '袋', purchasePrice: 50, status: 1 })
});
const warehouses = await api('/inventory/warehouses');
const warehouseId = warehouses.records[0].id;
const orderId = await api('/purchase/orders', {
  method: 'POST',
  body: JSON.stringify({
    supplierId,
    items: [{ productId, quantity: 4, unitPrice: 50 }]
  })
});
await api(`/purchase/orders/${orderId}/confirm`, { method: 'POST' });
await api(`/purchase/orders/${orderId}/receive`, {
  method: 'POST',
  body: JSON.stringify({ warehouseId })
});
const order = await api(`/purchase/orders/${orderId}`);

const customerId = await api('/crm/customers', {
  method: 'POST',
  body: JSON.stringify({ name: `财务UI客户_${suffix}`, type: 'COMPANY', status: 1 })
});
const contractId = await api('/sales/contracts', {
  method: 'POST',
  body: JSON.stringify({
    customerId,
    title: `财务UI合同_${suffix}`,
    type: 'PRODUCT',
    taxRate: 0.13,
    items: [{ productName: '服务A', quantity: 10, unitPrice: 100, taxRate: 0.13, costPrice: 60 }]
  })
});
await api(`/sales/contracts/${contractId}/submit`, { method: 'POST' });
await api(`/sales/contracts/${contractId}/activate`, { method: 'POST' });
console.log('SEED', order.code, `CG → payable 200; contract → 3 plans`);

const c = await open();
const bodyText = async () => (await c.eval('document.body.innerText')).replace(/\n+/g, ' | ');

async function typeModalNumber(text) {
  await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];const n=m.querySelector('.n-input-number input');if(!n)return 'no';n.focus();n.select();})()`);
  await c.send('Input.insertText', { text });
  await c.sleep(300);
  await c.send('Input.dispatchKeyEvent', { type: 'keyDown', key: 'Tab', code: 'Tab', windowsVirtualKeyCode: 9 });
  await c.send('Input.dispatchKeyEvent', { type: 'keyUp', key: 'Tab', code: 'Tab', windowsVirtualKeyCode: 9 });
  await c.sleep(400);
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

// 应收
await c.go('http://localhost:9527/finance/receivable', 6000);
console.log('RECEIVABLE_PAGE', (await bodyText()).slice(0, 900));
console.log('R_RECEIVE_OPEN', await c.eval(`(()=>{const rows=[...document.querySelectorAll('tbody tr')];const row=rows.find(r=>r.innerText.includes(${JSON.stringify('财务UI合同_' + suffix)}));if(!row)return 'no-row';const b=[...row.querySelectorAll('button')].find(x=>x.innerText.trim()==='收款');if(!b)return 'no-button';b.click();return 'ok';})()`));
await c.sleep(1200);
await typeModalNumber('100');
console.log('R_MODAL', await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];return m?m.innerText.replace(/\\n+/g,' | '):'no';})()`));
console.log('R_SUBMIT', await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='确认收款');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(3000);
console.log('R_AFTER', (await bodyText()).slice(0, 900));
await c.shot('e:/huagong/shots/finance-receivable.png');

// 应付
await c.go('http://localhost:9527/finance/payable', 6000);
console.log('PAYABLE_PAGE', (await bodyText()).slice(0, 900));
console.log('P_PAY_OPEN', await c.eval(`(()=>{const rows=[...document.querySelectorAll('tbody tr')];const row=rows.find(r=>r.innerText.includes(${JSON.stringify(order.code)}));if(!row)return 'no-row';const b=[...row.querySelectorAll('button')].find(x=>x.innerText.trim()==='付款');if(!b)return 'no-button';b.click();return 'ok';})()`));
await c.sleep(1200);
await typeModalNumber('100');
console.log('P_MODAL', await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];return m?m.innerText.replace(/\\n+/g,' | '):'no';})()`));
console.log('P_SUBMIT', await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='确认付款');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(3000);
console.log('P_AFTER', (await bodyText()).slice(0, 900));
await c.shot('e:/huagong/shots/finance-payable.png');

console.log('P_RECORDS_OPEN', await c.eval(`(()=>{const rows=[...document.querySelectorAll('tbody tr')];const row=rows.find(r=>r.innerText.includes(${JSON.stringify(order.code)}));if(!row)return 'no-row';const b=[...row.querySelectorAll('button')].find(x=>x.innerText.trim()==='付款记录');if(!b)return 'no-button';b.click();return 'ok';})()`));
await c.sleep(2500);
console.log('P_RECORDS', (await bodyText()).slice(0, 900));
await c.shot('e:/huagong/shots/finance-payment-records.png');

c.close();
