import { open } from './cdp.mjs';
const c = await open();
const html = await c.eval(`(()=>{
  const cands=[...document.querySelectorAll('[id*=menu], [class*=menu], [class*=nav], [class*=left]')].slice(0,60);
  return cands.map(e=>e.tagName+'#'+e.id+'.'+(e.className||'')).join('|');
})()`);
console.log(html);
const body = await c.eval(`document.body.className+' :: '+[...document.querySelectorAll('body>div')].map(e=>e.id+'/'+e.className).slice(0,30).join('|')`);
console.log(body);
c.close();
