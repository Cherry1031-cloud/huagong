import { open } from './cdp.mjs';
const c = await open();
const r1 = await c.eval(`(()=>{
  const d=document.getElementById('frmbody').contentDocument;
  const lf=d.getElementById('leftFrame').contentDocument;
  const el=lf.getElementById('nmd1');
  if(!el) return 'no el';
  el.click();
  return 'clicked';
})()`);
console.log(r1);
await c.sleep(3000);
const r2 = await c.eval(`(()=>{
  const d=document.getElementById('frmbody').contentDocument;
  const lf=d.getElementById('leftFrame').contentDocument;
  const p=lf.querySelector('.menuPanel');
  return JSON.stringify({text:(p?p.innerText:'').slice(0,1000), len:(p?p.innerHTML.length:0), body:(lf.body.innerText||'').slice(0,800)});
})()`);
console.log(r2);
await c.shot('e:/huagong/shots/nav_std2.png');
c.close();
