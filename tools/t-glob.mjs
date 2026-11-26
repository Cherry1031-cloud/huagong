import { open } from './cdp.mjs';
const c = await open();
const r = await c.eval(`JSON.stringify(Object.keys(window).filter(k=>/menu|nav|Menu|Nav/.test(k)))`);
console.log(r);
const r2 = await c.eval(`JSON.stringify(Object.keys(window.top).filter(k=>/menu|nav|Menu|Nav/.test(k)))`);
console.log(r2);
const r3 = await c.eval(`typeof window.top.StdMenuData + '|' + typeof window.top.MenuData + '|' + typeof window.top.AllMenus`);
console.log(r3);
c.close();
