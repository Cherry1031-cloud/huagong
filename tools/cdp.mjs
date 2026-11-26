// Minimal Chrome DevTools Protocol client (no deps, Node 22 global WebSocket)
const PORT = process.env.CDP_PORT || 9222;

async function wsUrl() {
  const list = await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json();
  const page = list.find(t => t.type === 'page') || list[0];
  return page.webSocketDebuggerUrl;
}

export async function open() {
  const ws = new WebSocket(await wsUrl());
  await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
  let id = 0;
  const pending = new Map();
  const listeners = [];
  const eventLog = [];
  ws.onmessage = ev => {
    const msg = JSON.parse(ev.data);
    if (msg.id && pending.has(msg.id)) {
      const { resolve, reject } = pending.get(msg.id);
      pending.delete(msg.id);
      msg.error ? reject(new Error(JSON.stringify(msg.error))) : resolve(msg.result);
    } else if (msg.method) {
      eventLog.push(msg);
      if (eventLog.length > 500) eventLog.shift();
      for (const l of listeners) l(msg);
    }
  };
  const send = (method, params = {}) => new Promise((resolve, reject) => {
    const mid = ++id;
    pending.set(mid, { resolve, reject });
    ws.send(JSON.stringify({ id: mid, method, params }));
  });
  const waitEvent = (method, timeout = 30000) => new Promise((resolve, reject) => {
    const t = setTimeout(() => reject(new Error('timeout ' + method)), timeout);
    const l = msg => { if (msg.method === method) { clearTimeout(t); listeners.splice(listeners.indexOf(l), 1); resolve(msg.params); } };
    listeners.push(l);
  });
  await send('Page.enable');
  await send('Runtime.enable');
  await send('Network.enable');

  const sleep = ms => new Promise(r => setTimeout(r, ms));

  return {
    send, sleep, waitEvent,
    onEvent(fn) { listeners.push(fn); },
    events() { return eventLog; },
    async setCookie(name, value, domain, path = '/') {
      await send('Network.setCookie', { name, value, domain, path, url: `https://${domain}/`, secure: true, httpOnly: true });
    },
    async cookies() {
      return (await send('Network.getCookies', { urls: ['https://demo12.zbintel.com:8220/'] })).cookies;
    },
    async go(url, wait = 3500) {
      const loaded = waitEvent('Page.loadEventFired', 40000).catch(() => {});
      await send('Page.navigate', { url });
      await loaded; await sleep(wait);
    },
    async eval(expr, awaitPromise = true) {
      const r = await send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise, userGesture: true });
      if (r.exceptionDetails) throw new Error(JSON.stringify(r.exceptionDetails).slice(0, 500));
      return r.result.value;
    },
    async shot(file, fullPage = false) {
      let clip;
      if (fullPage) {
        const m = await send('Page.getLayoutMetrics');
        const { width, height } = m.cssContentSize || m.contentSize;
        clip = { x: 0, y: 0, width: Math.min(width, 2200), height: Math.min(height, 8000), scale: 1 };
      }
      const r = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: fullPage, ...(clip ? { clip } : {}) });
      const fs = await import('fs');
      fs.writeFileSync(file, Buffer.from(r.data, 'base64'));
      return file;
    },
    close() { ws.close(); }
  };
}
