import { open } from './cdp.mjs';
const c = await open();
await c.send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 2, mobile: true });
await c.send('Emulation.setUserAgentOverride', { userAgent: 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1' });
await c.go('https://demo12.zbintel.com:8220/SYSA/mobilephone/', 6000);
console.log(await c.eval(`document.title + ' | ' + location.href + ' | ' + (document.body.innerText||'').slice(0,600)`));
await c.shot('e:/huagong/shots/mobile.png');
c.close();
