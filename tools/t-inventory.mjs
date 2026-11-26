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
await c.go('http://localhost:9527/inventory/product', 6000);
console.log('PRODUCT_PAGE', await c.eval('location.href + " | " + document.title'));
console.log((await c.eval('document.body.innerText')).slice(0, 600).replace(/\n+/g, ' | '));
await c.shot('e:/huagong/shots/inventory-product.png');

const opened = await c.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='新增产品');if(!b)return 'no';b.click();return 'ok';})()`);
console.log('OPEN', opened);
await c.sleep(1000);
const name = '库存产品_' + Date.now().toString().slice(-5);
const filled = await c.eval(`(()=>{const m=document.querySelector('.n-modal');if(!m)return 'no-modal';const i=[...m.querySelectorAll('input')].find(x=>x.type==='text');if(!i)return 'no-input';const s=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;s.call(i,${JSON.stringify(name)});i.dispatchEvent(new Event('input',{bubbles:true}));return 'ok';})()`);
console.log('FILL', filled, name);
await c.eval(`(()=>{const m=document.querySelector('.n-modal');const b=[...m.querySelectorAll('button')].find(x=>x.innerText.trim()==='保存');b.click();})()`);
await c.sleep(3000);
console.log('HAS_PRODUCT', await c.eval(`document.body.innerText.includes(${JSON.stringify(name)})`));
await c.shot('e:/huagong/shots/inventory-product-created.png');

await c.go('http://localhost:9527/inventory/warehouse', 6000);
console.log('WAREHOUSE_PAGE', (await c.eval('document.body.innerText')).slice(0, 500).replace(/\n+/g, ' | '));
await c.shot('e:/huagong/shots/inventory-warehouse.png');
c.close();
