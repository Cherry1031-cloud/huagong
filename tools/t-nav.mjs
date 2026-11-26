import { open } from './cdp.mjs';
const c = await open();
const out = await c.eval(`(()=>{
  const d=document.getElementById('frmbody').contentDocument;
  const lf=d.getElementById('leftFrame').contentDocument;
  const html=lf.getElementById('navContain') ? lf.getElementById('navContain').innerHTML : lf.body.innerHTML;
  return JSON.stringify({len:html.length, head:html.slice(0,3000)});
})()`);
const o=JSON.parse(out); console.log(o.len); console.log(o.head);
c.close();
