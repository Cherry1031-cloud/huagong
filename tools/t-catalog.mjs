import { open } from './cdp.mjs';
import fs from 'fs';
const c = await open();
const r = await c.eval(`(async()=>{
  const t = await (await fetch('/SYSN/json/comm/MyMenuApi.ashx?actionName=GetMyMenuPageJsonString',{credentials:'include'})).text();
  const o = eval('('+t+')');
  return JSON.stringify({keys:Object.keys(o), sizes:Object.fromEntries(Object.entries(o).map(([k,v])=>[k, Array.isArray(v)?v.length:typeof v]))});
})()`);
console.log(r);
const full = await c.eval(`(async()=>{
  const t = await (await fetch('/SYSN/json/comm/MyMenuApi.ashx?actionName=GetMyMenuPageJsonString',{credentials:'include'})).text();
  const o = eval('('+t+')');
  return JSON.stringify(o);
})()`);
fs.writeFileSync('catalog.json', full);
console.log('saved', full.length);
c.close();
