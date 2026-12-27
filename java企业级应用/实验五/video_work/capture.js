// CDP 驱动 Edge，1080p 下截取应用各状态画面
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
  const page = pages.find((t) => /about:blank/.test(t.url)) || pages[0];
  if (!page) throw new Error('no page target');
  const ws = new WebSocket(page.webSocketDebuggerUrl);
  await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', rej); });

  let id = 0;
  const pending = new Map();
  ws.addEventListener('message', (ev) => {
    const msg = JSON.parse(ev.data.toString());
    if (msg.id && pending.has(msg.id)) { pending.get(msg.id)(msg); pending.delete(msg.id); }
  });
  const send = (method, params = {}) => new Promise((resolve) => {
    const mid = ++id;
    pending.set(mid, resolve);
    ws.send(JSON.stringify({ id: mid, method, params }));
  });
  const evalJs = async (expr) => {
    const r = await send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true });
    return r.result && r.result.result ? r.result.result.value : undefined;
  };
  const shot = async (name) => {
    const r = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false });
    const b64 = r.result.data;
    fs.writeFileSync(path.join(OUT, `${name}.png`), Buffer.from(b64, 'base64'));
    console.log('shot', name, Buffer.byteLength(b64) / 1024, 'KB');
  };

  await send('Page.enable');
  await send('Runtime.enable');
  await send('Page.setDeviceMetricsOverride', { width: 1920, height: 1080, deviceScaleFactor: 1, mobile: false });

  await send('Page.navigate', { url: 'http://localhost:5175/' });
  // 等待页面加载 + 数据与图表渲染
  for (let i = 0; i < 30; i++) {
    const st = await evalJs('document.readyState');
    if (st === 'complete') break;
    await sleep(300);
  }
  await sleep(3000);

  // 1) 门户首页
  await shot('portal');

  // 2) 打开首条新闻 -> 阅读器抽屉
  await evalJs(`(() => { const el=document.querySelector('.lead'); if(el){el.click(); return true;} return false; })()`);
  await sleep(1400);
  await shot('reader');

  // 3) 数据分析看板
  await evalJs(`(() => { const t=[...document.querySelectorAll('.tabs .tab')]; t[1].click(); return t.length; })()`);
  await sleep(2600);
  await shot('analytics');

  // 4) 爬虫控制台
  await evalJs(`(() => { const t=[...document.querySelectorAll('.tabs .tab')]; t[2].click(); return t.length; })()`);
  await sleep(1800);
  await shot('console');

  // 5) 新增数据源弹窗
  await evalJs(`(() => { const b=[...document.querySelectorAll('button')].find(x=>x.textContent.includes('新增数据源')); if(b){b.click(); return true;} return false; })()`);
  await sleep(900);
  await shot('dialog');

  ws.close();
  console.log('DONE');
})().catch((e) => { console.error(e); process.exit(1); });
