import { open } from './cdp.mjs';

const c = await open();
const bodyText = async () => (await c.eval('document.body.innerText')).replace(/\n+/g, ' | ');

await c.go('http://localhost:9527/login', 3000);
await c.eval('localStorage.clear()');
await c.go('http://localhost:9527/login', 5000);
await c.eval(`(()=>{
  const set=(el,v)=>{if(!el)return;const s=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;s.call(el,v);el.dispatchEvent(new Event('input',{bubbles:true}));};
  const inputs=[...document.querySelectorAll('input')];
  set(inputs.find(i=>i.type==='text'||i.type===''),'admin');
  set(inputs.find(i=>i.type==='password'),'Admin@123');
  [...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='确认').click();
})()`);
await c.sleep(8000);

console.log('HOME', (await bodyText()).slice(0, 400));
console.log('BADGE', await c.eval(`document.querySelector('.n-badge sup')?.innerText || 'none'`));
console.log('OPEN', await c.eval(`(()=>{const b=document.querySelector('.n-badge button');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(2500);
console.log('DRAWER', (await bodyText()).slice(0, 1400));
await c.shot('e:/huagong/shots/notifications.png');

console.log('READ_ALL', await c.eval(`(()=>{const b=[...document.querySelectorAll('.n-drawer button')].find(x=>x.innerText.trim()==='全部已读');if(!b)return 'no';b.click();return 'ok';})()`));
await c.sleep(2500);
console.log('UNREAD_AFTER', await c.eval(`document.querySelector('.n-badge sup')?.innerText || 'none'`));
console.log('DRAWER_AFTER', (await bodyText()).slice(0, 900));

const first = await c.eval(`(()=>{const items=[...document.querySelectorAll('.n-drawer .rounded-6px')];if(!items.length)return 'no-item';items[0].click();return items[0].innerText.slice(0,80);})()`);
console.log('CLICK_ITEM', first);
await c.sleep(3000);
console.log('URL_AFTER_CLICK', await c.eval('location.href'));

c.close();
