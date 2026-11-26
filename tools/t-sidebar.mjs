import { open } from './cdp.mjs';
const c = await open();
const info = await c.eval(`(()=>{
  const d=document.getElementById('frmbody').contentDocument;
  const links=[...d.querySelectorAll('a')].map(a=>({t:a.innerText.trim().replace(/\\s+/g,' '),u:a.getAttribute('href')}));
  return JSON.stringify({title:d.title, url:d.location.href, count:links.length, links});
})()`);
const o = JSON.parse(info);
console.log(o.title, o.url, o.count);
for (const l of o.links.slice(0, 120)) console.log(JSON.stringify(l));
await c.shot('e:/huagong/shots/home2.png');
c.close();
