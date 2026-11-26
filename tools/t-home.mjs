import { open } from './cdp.mjs';
// Demo session cookies are supplied via env vars; never commit real values.
// Required: DEMO_ZBCCSN, DEMO_ZBCCSN_US, DEMO_SESSION_ID
const c = await open();
const d = 'demo12.zbintel.com';
const cookies = {
  ZBCCSN: process.env.DEMO_ZBCCSN || '',
  ZBCCSN_US_OH7C: process.env.DEMO_ZBCCSN_US || '',
  '8NL4ZNOH7Czbinfolang': process.env.DEMO_LANG || '1',
  'ASP.NET_SessionId': process.env.DEMO_SESSION_ID || '',
};
for (const [name, value] of Object.entries(cookies)) {
  if (value) await c.setCookie(name, value, d);
}
await c.go('https://demo12.zbintel.com:8220/SYSN/view/init/home.ashx', 6000);
const title = await c.eval('document.title');
const text = await c.eval('document.body.innerText.slice(0,3000)');
console.log('TITLE:', title);
console.log(text);
await c.shot('e:/huagong/shots/home.png');
await c.shot('e:/huagong/shots/home_full.png', true);
c.close();
