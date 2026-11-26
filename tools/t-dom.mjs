import { open } from './cdp.mjs';
const c = await open();
const frames = await c.eval(`JSON.stringify([...document.querySelectorAll('iframe')].map(f=>({id:f.id,cls:f.className,src:f.src})))`);
console.log('IFRAMES:', frames);
const top = await c.eval(`JSON.stringify([...document.querySelectorAll('.bodydiv > *, body > div')].map(e=>({tag:e.tagName,id:e.id,cls:e.className,html:e.innerHTML.slice(0,120)})))`);
console.log('BODY:', top);
c.close();
