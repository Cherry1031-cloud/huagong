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
const customerId = await api('/crm/customers', {
  method: 'POST',
  body: JSON.stringify({ name: `绩效UI客户_${suffix}`, type: 'COMPANY', status: 1 })
});
const contractId = await api('/sales/contracts', {
  method: 'POST',
  body: JSON.stringify({
    customerId,
    title: `绩效UI合同_${suffix}`,
    type: 'PRODUCT',
    taxRate: 0,
    items: [{ productName: '产品A', quantity: 10, unitPrice: 100, taxRate: 0, costPrice: 60 }]
  })
});
await api(`/sales/contracts/${contractId}/submit`, { method: 'POST' });
await api(`/sales/contracts/${contractId}/activate`, { method: 'POST' });
await api(`/sales/contracts/${contractId}/complete`, { method: 'POST' });
const contract = await api(`/sales/contracts/${contractId}`);

const salaryPage = await api('/performance/salary-configs?current=1&size=10&keyword=admin');
if (salaryPage.total === 0) {
  await api('/performance/salary-configs', {
    method: 'POST',
    body: JSON.stringify({ userId: 1000, baseSalary: 5000, status: 1 })
  });
}
const period = new Date().toISOString().slice(0, 7);
console.log('SEED', contract.code, 'commission 12, period', period);

const c = await open();
const bodyText = async () => (await c.eval('document.body.innerText')).replace(/\n+/g, ' | ');

async function clickButton(text) {
  return c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()===${JSON.stringify(text)});if(!b)return 'no';b.click();return 'ok';})()`);
}

async function typeModalNumber(index, text) {
  await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];const ns=[...m.querySelectorAll('.n-input-number input')];const n=ns[${index}];if(!n)return 'no';n.focus();n.select();})()`);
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

await c.go('http://localhost:9527/performance/commission', 6000);
console.log('COMMISSION_PAGE', (await bodyText()).slice(0, 900));
await c.shot('e:/huagong/shots/performance-commission.png');

await c.go('http://localhost:9527/performance/commission-rule', 6000);
console.log('RULE_PAGE', (await bodyText()).slice(0, 700));
await c.shot('e:/huagong/shots/performance-rule.png');

await c.go('http://localhost:9527/performance/salary', 6000);
console.log('SALARY_PAGE', (await bodyText()).slice(0, 700));
await c.shot('e:/huagong/shots/performance-salary.png');

await c.go('http://localhost:9527/performance/payroll', 6000);
console.log('PAYROLL_PAGE', (await bodyText()).slice(0, 700));
console.log('GEN', await clickButton('生成工资单'));
await c.sleep(3000);
console.log('PAYROLL_GENERATED', (await bodyText()).slice(0, 1000));
await c.shot('e:/huagong/shots/performance-payroll.png');

console.log('EDIT_OPEN', await c.eval(`(()=>{const rows=[...document.querySelectorAll('tbody tr')];const row=rows.find(r=>r.innerText.includes('admin'));if(!row)return 'no-row';const b=[...row.querySelectorAll('button')].find(x=>x.innerText.trim()==='调整');if(!b)return 'no-button';b.click();return 'ok';})()`));
await c.sleep(1200);
await typeModalNumber(0, '100');
await typeModalNumber(1, '50');
console.log('EDIT_MODAL', await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];return m?m.innerText.replace(/\\n+/g,' | '):'no';})()`));
console.log('EDIT_SAVE', await c.eval(`(()=>{const ms=[...document.querySelectorAll('.n-modal')];const m=ms[ms.length-1];const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='保存');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(3000);
console.log('PAYROLL_UPDATED', (await bodyText()).slice(0, 1000));

console.log('PAY_CLICK', await c.eval(`(()=>{const rows=[...document.querySelectorAll('tbody tr')];const row=rows.find(r=>r.innerText.includes('admin'));if(!row)return 'no-row';const b=[...row.querySelectorAll('button')].find(x=>x.innerText.trim()==='发放');if(!b)return 'no-button';b.click();return 'ok';})()`));
await c.sleep(800);
console.log('PAY_POP', await c.eval(`(()=>{const b=[...document.querySelectorAll('.n-popconfirm__action .n-button')].find(x=>x.innerText.trim()==='确认');if(!b)return 'no-popconfirm';b.click();return 'ok';})()`));
await c.sleep(3000);
console.log('PAYROLL_PAID', (await bodyText()).slice(0, 1000));
await c.shot('e:/huagong/shots/performance-payroll-paid.png');

c.close();
