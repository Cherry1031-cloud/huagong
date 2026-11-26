import { open } from './cdp.mjs';
const c = await open();
const out = await c.eval(`(()=>{
  const d=document.getElementById('frmbody').contentDocument;
  const lf=d.getElementById('leftFrame').contentDocument;
  const w=d.getElementById('leftFrame').contentWindow;
  try{ w.showStaNav ? w.showStaNav() : (w.goBackStaNav && w.goBackStaNav()); }catch(e){ return 'ERR '+e.message; }
  return 'ok';
})()`);
console.log(out);
await c.sleep(1500);
const tree = await c.eval(`(()=>{
  const d=document.getElementById('frmbody').contentDocument;
  const lf=d.getElementById('leftFrame').contentDocument;
  const nodes=[...lf.querySelectorAll('#muneMainNav a, #leftMune a')].map(a=>({t:a.innerText.trim(),on:a.getAttribute('onclick')||'', id:a.id}));
  const panels=[...lf.querySelectorAll('.menuPanel')].map(p=>({cls:p.className, len:p.innerHTML.length, text:p.innerText.slice(0,200)}));
  return JSON.stringify({n:nodes.length, nodes:nodes.slice(0,40), panels});
})()`);
console.log(tree.slice(0,4000));
await c.shot('e:/huagong/shots/nav_standard.png');
c.close();
