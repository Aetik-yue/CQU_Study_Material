// 补拍：栏目筛选后的门户
const http = require('http');
const fs = require('fs');
const path = require('path');
const { WebSocket } = globalThis;

const PORT = 9222;
const OUT = path.join(__dirname, 'shots');
fs.mkdirSync(OUT, { recursive: true });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function getJson(url) {
  return new Promise((resolve, reject) => {
    http.get(url, (res) => {
      let buf = '';
      res.on('data', (c) => (buf += c));
      res.on('end', () => { try { resolve(JSON.parse(buf)); } catch (e) { reject(e); } });
    }).on('error', reject);
  });
}

(async () => {
  const targets = await getJson(`http://127.0.0.1:${PORT}/json/list`);
  const pages = targets.filter((t) => t.type === 'page');
  const page = pages.find((t) => /about:blank|localhost/.test(t.url)) || pages[0];
  const ws = new WebSocket(page.webSocketDebuggerUrl);
  await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', rej); });

  let id = 0;
  const pending = new Map();
  ws.addEventListener('message', (ev) => {
    const msg = JSON.parse(ev.data.toString());
    if (msg.id && pending.has(msg.id)) { pending.get(msg.id)(msg); pending.delete(msg.id); }
  });
  const send = (method, params = {}) => new Promise((resolve) => {
    const mid = ++id; pending.set(mid, resolve);
    ws.send(JSON.stringify({ id: mid, method, params }));
  });
  const evalJs = async (expr) => {
    const r = await send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true });
    return r.result && r.result.result ? r.result.result.value : undefined;
  };
  const shot = async (name) => {
    const r = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false });
    fs.writeFileSync(path.join(OUT, `${name}.png`), Buffer.from(r.result.data, 'base64'));
    console.log('shot', name);
  };

  await send('Page.enable');
  await send('Runtime.enable');
  await send('Page.setDeviceMetricsOverride', { width: 1920, height: 1080, deviceScaleFactor: 1, mobile: false });
  await send('Page.navigate', { url: 'http://localhost:5175/' });
  for (let i = 0; i < 30; i++) { if ((await evalJs('document.readyState')) === 'complete') break; await sleep(300); }
  await sleep(2800);

  // 点击「重大要闻」栏目筛选（cat 第 2 个）
  await evalJs(`(() => { const c=[...document.querySelectorAll('.cats .cat')]; c[1].click(); return c.length; })()`);
  await sleep(1500);
  await shot('portal_filter');

  ws.close();
  console.log('DONE');
})().catch((e) => { console.error(e); process.exit(1); });
