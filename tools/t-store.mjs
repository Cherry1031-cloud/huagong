import { open } from './cdp.mjs';
const c = await open();
const r = await c.eval(`(()=>{const o={};for(let i=0;i<localStorage.length;i++){const k=localStorage.key(i);o[k]=(localStorage.getItem(k)||'').length}return JSON.stringify(o)})()`);
console.log('LOCAL', r);
const s = await c.eval(`(()=>{const o={};for(let i=0;i<sessionStorage.length;i++){const k=sessionStorage.key(i);o[k]=(sessionStorage.getItem(k)||'').length}return JSON.stringify(o)})()`);
console.log('SESSION', s);
const w = await c.eval(`(()=>{
 const f=document.getElementById('frmbody').contentDocument.getElementById('leftFrame').contentWindow;
 return JSON.stringify(Object.keys(f).filter(k=>!k.startsWith('on')).slice(0,80));
})()`);
console.log('FRAMEKEYS', w);
c.close();
