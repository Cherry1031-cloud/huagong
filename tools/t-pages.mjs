import { open } from './cdp.mjs';
const c = await open();
c.onEvent(msg => {
  if (msg.method === 'Runtime.exceptionThrown') console.log('EXC', JSON.stringify(msg.params.exceptionDetails).slice(0, 800));
  if (msg.method === 'Runtime.consoleAPICalled' && msg.params.type === 'error') console.log('CONSOLE', JSON.stringify(msg.params.args).slice(0, 600));
});
await c.send('Runtime.enable');
await c.send('Log.enable');

await c.go('http://localhost:9527/login', 3000);
await c.eval('localStorage.clear()');
await c.go('http://localhost:9527/login', 5000);
await c.eval(`(()=>{
  const set=(el,v)=>{const s=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;s.call(el,v);el.dispatchEvent(new Event('input',{bubbles:true}));};
  const inputs=[...document.querySelectorAll('input')];
  const user=inputs.find(i=>i.type==='text'||i.type==='');
  const pwd=inputs.find(i=>i.type==='password');
  set(user,'admin'); set(pwd,'Admin@123');
  const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='确认'); b.click();
  return 'ok';
})()`);
await c.sleep(9000);
console.log('HOME', await c.eval('location.href + " | " + document.title'));
console.log('HOME_TEXT', (await c.eval('document.body.innerText')).slice(0, 300).replace(/\n+/g, ' | '));
await c.shot('e:/huagong/shots/home-erp.png');

for (const [path, name] of [['/system/user', 'system-user'], ['/system/role', 'system-role'], ['/system/menu', 'system-menu']]) {
  await c.go(`http://localhost:9527${path}`, 6000);
  console.log(path, '=>', await c.eval('location.href + " | " + document.title'));
  console.log((await c.eval('document.body.innerText')).slice(0, 500).replace(/\n+/g, ' | '));
  await c.shot(`e:/huagong/shots/${name}.png`);
}
c.close();
