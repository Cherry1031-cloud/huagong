import { open } from './cdp.mjs';
const c = await open();
await c.send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 2, mobile: true });
await c.go('https://demo12.zbintel.com:8220/SYSA/mobilephone/', 8000);
console.log(await c.eval(`document.title + ' | ' + location.href + ' | ' + (document.documentElement.outerHTML||'').slice(0,800)`));
await c.shot('e:/huagong/shots/mobile.png');
c.close();
