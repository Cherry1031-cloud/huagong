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
await c.go('http://localhost:9527/user-center', 6000);
console.log('URL', await c.eval('location.href + " | " + document.title'));
console.log((await c.eval('document.body.innerText')).slice(0, 700).replace(/\n+/g, ' | '));
await c.shot('e:/huagong/shots/user-center.png');
c.close();
