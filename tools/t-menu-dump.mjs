import { open } from './cdp.mjs';
const c = await open();
await c.go('https://demo12.zbintel.com:8220/SYSN/view/init/home.ashx', 7000);
const r = await c.eval(`(()=>{
  const d=document.getElementById('frmbody').contentDocument;
  const lf=d.getElementById('leftFrame').contentDocument;
  const items=[...lf.querySelectorAll('[onclick*=execMenuByNodeAttr], [navid]')].map(e=>({
     t:(e.innerText||'').trim().replace(/\\s+/g,' '),
     oc:e.getAttribute('onclick')||'',
     id:e.getAttribute('navid')||''
  })).filter(x=>x.t);
  return JSON.stringify({n:items.length, items:items.slice(0,200)});
})()`);
const o=JSON.parse(r);
console.log('COUNT', o.n);
for (const it of o.items) console.log(it.id, '|', it.t, '|', (it.oc.match(/&quot;([^&]*?)&quot;\)/)||[])[1] || it.oc.slice(0,80));
c.close();
