import { open } from './cdp.mjs';
const c = await open();
c.onEvent(msg => {
  if (msg.method === 'Runtime.exceptionThrown') console.log('EXC', JSON.stringify(msg.params.exceptionDetails).slice(0, 700));
});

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

await c.go('http://localhost:9527/crm/customer', 6000);
console.log('URL', await c.eval('location.href + " | " + document.title'));
console.log((await c.eval('document.body.innerText')).slice(0, 600).replace(/\n+/g, ' | '));
await c.shot('e:/huagong/shots/crm-customer.png');

const opened = await c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='新增客户');if(!b)return 'no';b.click();return 'ok';})()`);
console.log('OPEN_MODAL', opened);
await c.sleep(1200);

const name = 'UI客户_' + Date.now().toString().slice(-6);
const filled = await c.eval(`(()=>{
  const modal=document.querySelector('.n-modal');
  if(!modal) return 'no-modal';
  const set=(el,v)=>{const s=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;s.call(el,v);el.dispatchEvent(new Event('input',{bubbles:true}));};
  const input=[...modal.querySelectorAll('input')].find(i=>i.type==='text');
  if(!input) return 'no-input';
  set(input, ${JSON.stringify(name)});
  return 'filled';
})()`);
console.log('FILL', filled, name);
const saved = await c.eval(`(()=>{const modal=document.querySelector('.n-modal');const b=[...modal.querySelectorAll('button')].find(x=>x.innerText.trim()==='保存');if(!b)return 'no-save';b.click();return 'saved';})()`);
console.log('SAVE', saved);
await c.sleep(4000);
console.log('HAS_NAME', await c.eval(`document.body.innerText.includes(${JSON.stringify(name)})`));
console.log((await c.eval('document.body.innerText')).slice(0, 700).replace(/\n+/g, ' | '));
await c.shot('e:/huagong/shots/crm-customer-created.png');
c.close();
