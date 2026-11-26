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

for (const [path, name] of [['/system/dept', 'system-dept'], ['/system/dict', 'system-dict'], ['/system/audit', 'system-audit']]) {
  await c.go(`http://localhost:9527${path}`, 6000);
  console.log(path, '=>', await c.eval('location.href + " | " + document.title'));
  console.log((await c.eval('document.body.innerText')).slice(0, 420).replace(/\n+/g, ' | '));
  await c.shot(`e:/huagong/shots/${name}.png`);
}

await c.go('http://localhost:9527/system/role', 6000);
const clicked = await c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='菜单权限');if(!b)return 'no';b.click();return 'ok';})()`);
console.log('MENU_MODAL_CLICK', clicked);
await c.sleep(1500);
console.log('MODAL', (await c.eval('document.body.innerText')).slice(-500).replace(/\n+/g, ' | '));
await c.shot('e:/huagong/shots/role-menu-modal.png');
c.close();
