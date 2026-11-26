import { open } from './cdp.mjs';
const c = await open();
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
await c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='详情');b.click();})()`);
await c.sleep(2000);
await c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='新增跟进');b.click();})()`);
await c.sleep(1000);
const content = '前端跟进测试_' + Date.now().toString().slice(-5);
const filled = await c.eval(`(()=>{
  const modal=document.querySelector('.n-modal'); if(!modal) return 'no-modal';
  const ta=modal.querySelector('textarea'); if(!ta) return 'no-textarea';
  const s=Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype,'value').set;s.call(ta,${JSON.stringify(content)});ta.dispatchEvent(new Event('input',{bubbles:true}));
  return 'filled';
})()`);
console.log('FILL', filled, content);
const saved = await c.eval(`(()=>{const modal=document.querySelector('.n-modal');const b=[...modal.querySelectorAll('button')].find(x=>x.innerText.trim()==='保存');if(!b)return 'no';b.click();return 'ok';})()`);
console.log('SAVE', saved);
await c.sleep(3000);
console.log('HAS_CONTENT', await c.eval(`document.body.innerText.includes(${JSON.stringify(content)})`));
await c.shot('e:/huagong/shots/crm-followup-detail.png');

await c.go('http://localhost:9527/crm/follow-up', 6000);
console.log('PAGE', await c.eval('location.href + " | " + document.title'));
console.log((await c.eval('document.body.innerText')).slice(0, 500).replace(/\n+/g, ' | '));
await c.shot('e:/huagong/shots/crm-followup.png');
c.close();
