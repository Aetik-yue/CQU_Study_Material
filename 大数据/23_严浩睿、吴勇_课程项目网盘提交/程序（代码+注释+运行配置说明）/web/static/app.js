/**
 * Steam 玩家口碑与痛点分析平台 —— 前端交互与 ECharts 5 可视化脚本
 * 功能模块：
 *   Tab 1 口碑总览：三方剪刀差散点/柱状图、五语区好评率分化与游玩时长分桶图
 *   Tab 2 痛点与预警：6 维 ABSA 痛点雷达/漂移曲线、痛点×弃坑率四象限矩阵、Structured Streaming 实时告警流
 *   Tab 3 在线鉴评：对接后端 /api/predict 无泄露四分类在线推理与特征归因展示
 *   Tab 4 决策简报：对接后端 /api/rag_brief 混合向量检索（RRF）与制作人研发建议生成
 */
const CHART_INSTANCES = {};
const NO_ANIM = new URLSearchParams(window.location.search).get("noanim") === "1";

let OVERVIEW_DATA = null;
let ALERTS_LIST = [];
const GAME_DETAIL_CACHE = {};

const SHORT_GAME_NAMES = {
  "Monster Hunter Wilds": "怪猎：荒野",
  "Monster Hunter: World": "怪猎：世界",
  "Dragon's Dogma 2": "龙之信条2",
  "NARAKA: BLADEPOINT": "永劫无间",
  "Total War: WARHAMMER III": "全战：战锤3",
  "全面战争：战锤3": "全战：战锤3",
  "HELLDIVERS 2": "绝地潜兵2",
  "HELLDIVERS™ 2": "绝地潜兵2",
  "HELLDIVERS™ 绝地潜兵2": "绝地潜兵2",
  "Apex Legends": "Apex英雄",
  "Apex Legends™": "Apex英雄",
  "PUBG: BATTLEGROUNDS": "PUBG",
  "Counter-Strike 2": "CS2",
  "Cities: Skylines II": "天际线2",
  "《都市：天际线2》": "天际线2",
  "Battlefield 2042": "战地2042",
  "Battlefield™ 2042": "战地2042",
  "战地风云™ 2042": "战地2042",
  "Overwatch 2": "守望先锋2",
  "Overwatch® 2": "守望先锋2",
  "Destiny 2": "命运2",
  "命运2": "命运2",
  "Cyberpunk 2077": "赛博朋克2077",
  "赛博朋克 2077": "赛博朋克2077",
  "Elden Ring": "艾尔登法环",
  "ELDEN RING": "艾尔登法环",
  "Baldur's Gate 3": "博德之门3",
  "Black Myth: Wukong": "黑神话：悟空",
  "No Man's Sky": "无人深空",
  "No Man's Sky 无人深空": "无人深空",
  "Red Dead Redemption 2": "荒野大镖客2",
  "The Witcher 3: Wild Hunt": "巫师3",
  "巫师3：狂猎 — 重制版": "巫师3",
  "Starfield": "星空",
  "Palworld": "幻兽帕鲁",
  "Hollow Knight": "空洞骑士",
  "Sekiro: Shadows Die Twice": "只狼",
  "Sekiro™: Shadows Die Twice - GOTY Edition": "只狼",
  "Stardew Valley": "星露谷物语",
  "Dota 2": "Dota 2",
  "Warframe": "星际战甲",
  "Warframe 星际战甲": "星际战甲",
  "鬼谷八荒": "鬼谷八荒",
  "戴森球计划": "戴森球计划",
};

function shortGameName(name) {
  if (!name) return "";
  if (SHORT_GAME_NAMES[name]) return SHORT_GAME_NAMES[name];
  return name.length > 10 ? name.slice(0, 10) : name;
}

function escHtml(str) {
  return String(str || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function getChart(domId) {
  const el = document.getElementById(domId);
  if (!el || typeof echarts === "undefined") return null;
  if (!CHART_INSTANCES[domId]) {
    CHART_INSTANCES[domId] = echarts.init(el, null, { renderer: "canvas" });
  }
  return CHART_INSTANCES[domId];
}

function setChartOption(chart, opt) {
  if (!chart) return;
  chart.setOption(NO_ANIM ? Object.assign({}, opt, { animation: false }) : opt, true);
}

function resizeAllCharts() {
  Object.values(CHART_INSTANCES).forEach((c) => {
    if (c) c.resize();
  });
}
window.addEventListener("resize", resizeAllCharts);

const LIGHT_TOOLTIP = {
  backgroundColor: "#ffffff",
  borderColor: "#cbd5e1",
  borderWidth: 1,
  textStyle: { color: "#0f172a", fontSize: 12 },
};

function renderBriefMarkdown(md) {
  if (!md) return "";
  const esc = escHtml(md);
  const inlineFmt = (s) =>
    s
      .replace(/\*\*(.+?)\*\*/g, "<strong>$1</strong>")
      .replace(/`([^`]+)`/g, "<code>$1</code>");
  return esc
    .split(/\r?\n/)
    .map((line) => {
      const trimmed = line.trim();
      if (!trimmed) return '<div style="height:6px;"></div>';
      if (trimmed.startsWith("### ")) {
        return `<h3>${inlineFmt(trimmed.slice(4))}</h3>`;
      }
      if (trimmed.startsWith("- ")) {
        return `<div class="rag-li">• ${inlineFmt(trimmed.slice(2))}</div>`;
      }
      if (/^\*\*\d+\./.test(trimmed)) {
        return `<div class="rag-sec">${inlineFmt(trimmed)}</div>`;
      }
      return `<div>${inlineFmt(trimmed)}</div>`;
    })
    .join("");
}

async function fetchJSON(url, opts) {
  const res = await fetch(url, opts);
  return await res.json();
}

async function getGameDetail(aid) {
  if (!aid || aid === "ALL") return null;
  if (window.__OFFLINE_BUNDLE && window.__OFFLINE_BUNDLE.gamesDetail) {
    return window.__OFFLINE_BUNDLE.gamesDetail[aid] || null;
  }
  if (!GAME_DETAIL_CACHE[aid]) {
    GAME_DETAIL_CACHE[aid] = await fetchJSON(`/api/game/${aid}`);
  }
  return GAME_DETAIL_CACHE[aid];
}

async function switchTab(tabName) {
  document.querySelectorAll(".tab-btn").forEach((b) => {
    b.classList.toggle("active", b.dataset.tab === tabName);
  });
  document.querySelectorAll(".tab-pane").forEach((p) => {
    p.classList.toggle("active", p.id === `tab-${tabName}`);
  });
  setTimeout(async () => {
    resizeAllCharts();
    if (tabName === "overview") {
      await renderOverviewCharts();
    } else if (tabName === "painpoints") {
      await renderPainpointsTab();
    } else if (tabName === "predict" && !window.__predInit) {
      window.__predInit = true;
      await runPredict();
    } else if (tabName === "rag" && !window.__ragInit) {
      window.__ragInit = true;
      await runRagBrief();
    }
    resizeAllCharts();
  }, 40);
}

async function onGameChange(sourceTab) {
  const val =
    sourceTab === "painpoints"
      ? document.getElementById("pain-game-select").value
      : document.getElementById("game-select").value;
  document.getElementById("game-select").value = val;
  document.getElementById("pain-game-select").value = val;
  await renderOverviewCharts();
  await renderPainpointsTab();
}

function renderSourcePill(health) {
  const pill = document.getElementById("source-pill");
  const btn = document.getElementById("btn-reload-source");
  if (!pill) return;

  const mode = (health && health.source_mode) || "local_json_mirror";
  pill.className = "source-pill";
  pill.removeAttribute("title");

  if (mode === "offline") {
    pill.textContent = "离线单文件快照";
    pill.classList.add("pill-offline");
    if (btn) btn.style.display = "none";
    return;
  }

  if (btn) btn.style.display = "inline-block";
  if (mode === "mysql_live") {
    pill.textContent = `云端 MySQL · 10表实时 (${health.last_load_ms}ms)`;
    pill.classList.add("pill-mysql");
    pill.title = `${health.mysql_endpoint || ""} | 更新于 ${health.last_loaded_at || ""}`;
  } else if (mode === "mysql_partial_with_local_fallback") {
    pill.textContent = "云端 MySQL (部分本地补齐)";
    pill.classList.add("pill-offline");
    pill.title = health.fallback_reason || "";
  } else if (mode === "local_json_fallback") {
    pill.textContent = "本地缓存兜底 (MySQL未连)";
    pill.classList.add("pill-offline");
    pill.title = health.fallback_reason || "";
  } else {
    pill.textContent = "本地聚合缓存 (10表)";
    pill.classList.add("pill-local");
    pill.title = `加载耗时 ${health.last_load_ms || "--"}ms`;
  }
}

function applyOverviewKpisAndSelects(preservSelected = false) {
  const k = OVERVIEW_DATA.kpis || {};
  document.getElementById("kpi-raw").textContent = (k.raw_reviews || 371097).toLocaleString();
  document.getElementById("kpi-clean").textContent = `清洗保留 ${(k.clean_reviews || 367646).toLocaleString()} 条有效评论 (${k.retention_pct || 99.07}%)`;
  document.getElementById("kpi-hc").textContent = (k.hardcore_neg_count || 58708).toLocaleString();

  const sel1 = document.getElementById("game-select");
  const sel2 = document.getElementById("pain-game-select");
  const ragSel = document.getElementById("rag-appid");
  const prevOv = preservSelected ? sel1.value : "ALL";
  const prevRag = preservSelected ? ragSel.value : "2246340";

  while (sel1.options.length > 1) sel1.remove(1);
  while (sel2.options.length > 1) sel2.remove(1);
  ragSel.innerHTML = "";

  (OVERVIEW_DATA.games || []).forEach((g) => {
    const opt = document.createElement("option");
    opt.value = g.appid;
    opt.textContent = `${shortGameName(g.game_name)} (${g.total_reviews.toLocaleString()}条)`;
    sel1.appendChild(opt);
    sel2.appendChild(opt.cloneNode(true));
    const opt3 = opt.cloneNode(true);
    if (String(g.appid) === String(prevRag)) opt3.selected = true;
    ragSel.appendChild(opt3);
  });

  if (preservSelected) {
    sel1.value = prevOv;
    sel2.value = prevOv;
  }
}

async function reloadDataSource() {
  if (window.__OFFLINE_BUNDLE) return;
  const btn = document.getElementById("btn-reload-source");
  if (btn) {
    btn.disabled = true;
    btn.textContent = "刷新中…";
  }
  try {
    const health = await fetchJSON("/api/reload", { method: "POST" });
    Object.keys(GAME_DETAIL_CACHE).forEach((k) => delete GAME_DETAIL_CACHE[k]);
    const [ov, al] = await Promise.all([
      fetchJSON("/api/overview"),
      fetchJSON("/api/alerts"),
    ]);
    OVERVIEW_DATA = ov;
    ALERTS_LIST = al.alerts || [];
    renderSourcePill(health);
    applyOverviewKpisAndSelects(true);
    await renderOverviewCharts();
    await renderPainpointsTab();
  } finally {
    if (btn) {
      btn.disabled = false;
      btn.textContent = "刷新";
    }
  }
}

async function bootstrap() {
  if (window.__OFFLINE_BUNDLE) {
    OVERVIEW_DATA = window.__OFFLINE_BUNDLE.overview;
    ALERTS_LIST = (window.__OFFLINE_BUNDLE.alerts || {}).alerts || [];
    renderSourcePill({ source_mode: "offline" });
  } else {
    const [health, ov, al] = await Promise.all([
      fetchJSON("/api/health"),
      fetchJSON("/api/overview"),
      fetchJSON("/api/alerts"),
    ]);
    OVERVIEW_DATA = ov;
    ALERTS_LIST = al.alerts || [];
    renderSourcePill(health);
  }

  applyOverviewKpisAndSelects(false);

  const urlParams = new URLSearchParams(window.location.search);
  const reqTab = urlParams.get("tab") || "overview";
  if (["overview", "painpoints", "predict", "rag"].includes(reqTab) && reqTab !== "overview") {
    await switchTab(reqTab);
  } else {
    await renderOverviewCharts();
  }
}

async function renderOverviewCharts() {
  const aid = document.getElementById("game-select").value || "ALL";
  const useDeb = document.getElementById("toggle-debiased").checked;
  const gameDetail = await getGameDetail(aid);

  const ovInfo = gameDetail ? gameDetail.overview : null;
  document.getElementById("selected-game-meta").textContent = ovInfo
    ? `${shortGameName(ovInfo.game_name)} | 总评 ${ovInfo.total_reviews.toLocaleString()} | 原始 ${(ovInfo.raw_pos_rate * 100).toFixed(1)}% → 真实 ${(ovInfo.debiased_pos_rate * 100).toFixed(1)}%`
    : "当前视图：全站 29 款游戏聚合统计";

  // 1. 口碑脱水对比（仅保留原始 vs 真实两列，直观清楚）
  const gamesPick = [...(OVERVIEW_DATA.games || [])].slice(0, 8);
  const c1 = getChart("chart-scissors");
  if (c1) {
    setChartOption(c1, {
      backgroundColor: "transparent",
      tooltip: Object.assign({ trigger: "axis", axisPointer: { type: "shadow" } }, LIGHT_TOOLTIP),
      legend: { data: ["原始好评%", "脱水真实好评%"], textStyle: { color: "#475569", fontSize: 12 }, top: 0 },
      grid: { left: 46, right: 16, top: 42, bottom: 42 },
      xAxis: {
        type: "category",
        data: gamesPick.map((g) => shortGameName(g.game_name)),
        axisLabel: { color: "#334155", rotate: 16, fontSize: 12 },
        axisLine: { lineStyle: { color: "#cbd5e1" } },
      },
      yAxis: {
        type: "value",
        min: 0,
        max: 100,
        axisLabel: { color: "#64748b", formatter: "{value}%" },
        splitLine: { lineStyle: { color: "#e2e8f0" } },
      },
      series: [
        {
          name: "原始好评%",
          type: "bar",
          barMaxWidth: 22,
          data: gamesPick.map((g) => +(g.raw_pos_rate * 100).toFixed(0)),
          itemStyle: { color: "#cbd5e1", borderRadius: [4, 4, 0, 0] },
          label: { show: true, position: "top", color: "#64748b", fontSize: 10.5, formatter: "{c}%" },
        },
        {
          name: "脱水真实好评%",
          type: "bar",
          barMaxWidth: 22,
          data: gamesPick.map((g) => +(g.debiased_pos_rate * 100).toFixed(0)),
          itemStyle: { color: "#2563eb", borderRadius: [4, 4, 0, 0] },
          label: { show: true, position: "top", color: "#1d4ed8", fontWeight: 700, fontSize: 10.5, formatter: "{c}%" },
        },
      ],
    });
  }

  // 2. 跨语区评价差异
  const c2 = getChart("chart-lang-delta");
  if (c2) {
    if (gameDetail && (gameDetail.languages || []).length) {
      document.getElementById("title-lang-delta").textContent = `${shortGameName(ovInfo.game_name)} 五语区好评对比`;
      const langs = gameDetail.languages;
      setChartOption(c2, {
        backgroundColor: "transparent",
        tooltip: Object.assign({ trigger: "axis" }, LIGHT_TOOLTIP),
        grid: { left: 48, right: 20, top: 32, bottom: 32 },
        xAxis: { type: "category", data: langs.map((l) => l.language), axisLabel: { color: "#334155", fontSize: 12 }, axisLine: { lineStyle: { color: "#cbd5e1" } } },
        yAxis: { type: "value", min: 0, max: 100, axisLabel: { color: "#64748b", formatter: "{value}%" }, splitLine: { lineStyle: { color: "#e2e8f0" } } },
        series: [{
          name: useDeb ? "脱水好评%" : "原始好评%",
          type: "bar",
          barWidth: "40%",
          data: langs.map((l) => +((useDeb ? l.debiased_pos_rate : l.raw_pos_rate) * 100).toFixed(1)),
          itemStyle: { color: (p) => (p.name === "schinese" ? "#e11d48" : p.name === "english" ? "#2563eb" : "#d97706"), borderRadius: [5, 5, 0, 0] },
          label: { show: true, position: "top", color: "#0f172a", fontWeight: 700, formatter: "{c}%" },
        }],
      });
    } else {
      document.getElementById("title-lang-delta").textContent = "跨语区评价差异（简中 vs 英文）";
      const scRows = (OVERVIEW_DATA.lang_matrix || []).filter((r) => r.language === "schinese" && r.delta_vs_english != null);
      scRows.sort((a, b) => Math.abs(b.delta_vs_english) - Math.abs(a.delta_vs_english));
      const topSc = scRows.slice(0, 8);
      setChartOption(c2, {
        backgroundColor: "transparent",
        tooltip: Object.assign({ trigger: "axis" }, LIGHT_TOOLTIP),
        grid: { left: 102, right: 42, top: 16, bottom: 26 },
        xAxis: { type: "value", axisLabel: { color: "#64748b", formatter: "{value}%" }, splitLine: { lineStyle: { color: "#e2e8f0" } } },
        yAxis: { type: "category", inverse: true, data: topSc.map((r) => shortGameName(r.game_name)), axisLabel: { color: "#334155", fontSize: 12 }, axisLine: { lineStyle: { color: "#cbd5e1" } } },
        series: [{
          name: "简中 − 英文 Δ%",
          type: "bar",
          barMaxWidth: 22,
          data: topSc.map((r) => {
            const val = +((useDeb ? r.delta_debiased_vs_english : r.delta_vs_english) * 100).toFixed(1);
            return {
              value: val,
              label: {
                show: true,
                position: val >= 0 ? "right" : "insideRight",
                color: val >= 0 ? "#0f172a" : "#ffffff",
                fontWeight: 700,
                formatter: "{c}%",
              },
            };
          }),
          itemStyle: { color: (p) => (p.value >= 0 ? "#0d9488" : "#e11d48"), borderRadius: 4 },
        }],
      });
    }
  }
}

async function renderPainpointsTab() {
  const aid = document.getElementById("pain-game-select").value || "ALL";
  const gameDetail = await getGameDetail(aid);

  // 1. 6 大痛点 × 老玩家弃坑率四象限
  const chmRows = (gameDetail && (gameDetail.churn_matrix || []).length) ? gameDetail.churn_matrix : (OVERVIEW_DATA.churn_all || []);
  const cQuad = getChart("chart-churn-quad");
  if (cQuad && chmRows.length) {
    const meanX = +(chmRows.reduce((s, r) => s + r.mention_ratio * 100, 0) / chmRows.length).toFixed(2);
    const meanY = +(chmRows.reduce((s, r) => s + r.churn_rate * 100, 0) / chmRows.length).toFixed(2);
    const maxY = Math.max(36, Math.ceil(Math.max(...chmRows.map((r) => r.churn_rate * 100)) + 5));
    setChartOption(cQuad, {
      backgroundColor: "transparent",
      tooltip: Object.assign({
        formatter: (p) => `${p.data.name}<br/>提及占比: ${p.data.value[0].toFixed(1)}%<br/>永久弃坑率: ${p.data.value[1].toFixed(1)}%<br/>硬核差评数: ${p.data.cnt.toLocaleString()} 条`,
      }, LIGHT_TOOLTIP),
      grid: { left: 52, right: 48, top: 32, bottom: 38 },
      xAxis: { name: "占比%", max: 28, nameTextStyle: { color: "#475569" }, axisLabel: { color: "#475569" }, splitLine: { lineStyle: { color: "#e2e8f0" } } },
      yAxis: { name: "永久弃坑率%", max: maxY, nameTextStyle: { color: "#475569" }, axisLabel: { color: "#475569" }, splitLine: { lineStyle: { color: "#e2e8f0" } } },
      series: [{
        type: "scatter",
        data: chmRows.map((r) => ({
          name: r.aspect_name,
          cnt: r.hardcore_neg_count,
          value: [+(r.mention_ratio * 100).toFixed(2), +(r.churn_rate * 100).toFixed(2)],
          symbolSize: Math.max(22, Math.min(50, Math.sqrt(r.hardcore_neg_count) * 0.45)),
          itemStyle: { color: r.churn_rate * 100 >= meanY ? "#e11d48" : (r.mention_ratio * 100 >= meanX ? "#d97706" : "#2563eb"), opacity: 0.88 },
          label: { position: r.aspect_name === "联机与反作弊" ? "bottom" : "top" },
        })),
        label: { show: true, formatter: "{b}", color: "#0f172a", fontWeight: 700, fontSize: 12 },
        markLine: {
          silent: true,
          symbol: "none",
          lineStyle: { type: "dashed", color: "#94a3b8", width: 1.5 },
          label: { color: "#64748b", fontSize: 11 },
          data: [{ xAxis: meanX }, { yAxis: meanY }],
        },
      }],
    });
  }

  // 2. 近期突发留存危机预警 4 列简表（Top 6）
  const alertRows = (aid === "ALL" ? ALERTS_LIST : ALERTS_LIST.filter((a) => String(a.appid) === String(aid))).slice(0, 6);
  const tbody = document.getElementById("alerts-table-body");
  if (!alertRows.length) {
    tbody.innerHTML = '<tr><td colspan="4" style="text-align:center;color:#64748b;padding:24px;">该游戏近期未触发 6h 突发差评预警</td></tr>';
  } else {
    tbody.innerHTML = alertRows
      .map((a) => (
        `<tr>` +
        `<td>${escHtml(String(a.window_start || "").slice(5, 16))}</td>` +
        `<td style="font-weight:700;">${escHtml(shortGameName(a.game_name))}</td>` +
        `<td style="text-align:right;font-weight:700;color:#be123c;">${a.hardcore_neg_count} 条</td>` +
        `<td style="text-align:right;font-weight:700;">${(a.neg_rate * 100).toFixed(1)}%</td>` +
        `</tr>`
      ))
      .join("");
  }
}

const SAMPLE_REVIEWS = [
  { lang: "schinese", text: "玩了一百多个小时整体底子很扎实，但这次大更新之后主城和多人联机频繁掉帧闪退，延迟经常飙到200ms以上，官方再不修好性能优化和反作弊真的玩不下去了。", refund: false },
  { lang: "schinese", text: "40分钟闪退4次你要我怎么玩？驱动全最新依然报错崩溃，不得不退款。", refund: true },
  { lang: "schinese", text: "⣿⣿⣿⣿⠿⠿⠿⠿⠿⣿⠿⠿⣿ 义父弱突刺！义父弱突刺！复读打卡摸猫猫！！！！！！！！！！！！", refund: false },
  { lang: "english", text: "After 120 hours, the combat depth, soundtrack, and boss design remain phenomenal. Exploring every region feels rewarding even in late game.", refund: false },
];

function loadSampleReview(idx) {
  const s = SAMPLE_REVIEWS[idx];
  document.getElementById("pred-lang").value = s.lang;
  document.getElementById("pred-text").value = s.text;
  document.getElementById("pred-refund").checked = s.refund;
  runPredict();
}

function toggleLeakInputs() {
  const noLeak = document.getElementById("pred-noleak").checked;
  document.getElementById("leak-extra-row").style.display = noLeak ? "none" : "grid";
}

async function runPredict() {
  const payload = {
    text: document.getElementById("pred-text").value,
    language: document.getElementById("pred-lang").value,
    simulate_realtime_no_leak: document.getElementById("pred-noleak").checked,
    playtime_hours: Number(document.getElementById("pred-hours").value || 0),
    votes_up: Number(document.getElementById("pred-votes").value || 0),
    steam_purchase: document.getElementById("pred-purchase").checked,
    refunded: document.getElementById("pred-refund").checked,
  };
  let res;
  if (window.__OFFLINE_BUNDLE) {
    res = window.__OFFLINE_BUNDLE.samplePredict;
  } else {
    res = await fetchJSON("/api/predict", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
  }

  document.getElementById("pred-result-badge").textContent = `判定：${res.predicted_label}`;
  document.getElementById("pred-latency-badge").textContent = `耗时 ${res.latency_ms} ms`;
  document.getElementById("pred-valid-badge").textContent = `有效含金量 ${(res.probabilities.valid_value_score * 100).toFixed(1)}%`;

  document.getElementById("pred-aspects-row").innerHTML =
    `<span class="badge badge-blue">语区相对长度 ${res.rel_unit_len}×</span>` +
    (res.is_ascii_art_or_spam ? `<span class="badge badge-red">命中刷屏噪声特征</span>` : "") +
    (res.aspects || []).slice(0, 3).map((a) => `<span class="badge badge-amber">${escHtml(a.aspect)}: ${escHtml(a.keywords.join("/"))}</span>`).join("");

  const pChart = getChart("chart-pred-probs");
  if (pChart) {
    const p = res.probabilities;
    setChartOption(pChart, {
      backgroundColor: "transparent",
      grid: { left: 10, right: 48, top: 8, bottom: 14, containLabel: true },
      xAxis: { type: "value", max: 100, axisLabel: { color: "#64748b", formatter: "{value}%" }, splitLine: { lineStyle: { color: "#e2e8f0" } } },
      yAxis: { type: "category", inverse: true, data: ["0 玩梗/刷屏", "1 浅评宣泄", "2 建设好评", "3 硬核痛点"], axisLabel: { color: "#1e293b", fontSize: 12, fontWeight: 700 }, axisLine: { lineStyle: { color: "#cbd5e1" } } },
      series: [{
        type: "bar",
        barMaxWidth: 22,
        data: [+(p.c0_spam * 100).toFixed(1), +(p.c1_shallow * 100).toFixed(1), +(p.c2_constructive_pos * 100).toFixed(1), +(p.c3_hardcore_painpoint * 100).toFixed(1)],
        itemStyle: { color: (it) => ["#94a3b8", "#d97706", "#0d9488", "#e11d48"][it.dataIndex], borderRadius: [0, 5, 5, 0] },
        label: { show: true, position: "right", color: "#0f172a", fontWeight: 700, formatter: "{c}%" },
      }],
    });
  }

  document.getElementById("pred-sim-list").innerHTML = (res.top3_similar_hardcore || [])
    .slice(0, 2)
    .map((q, i) => {
      const txt = String(q.review_text || "");
      const clip = txt.length > 100 ? txt.slice(0, 100) + "…" : txt;
      return (
        `<div class="quote-card">` +
        `<span class="badge badge-blue">相似 #${i + 1}</span>` +
        `<span class="badge badge-amber">${escHtml(shortGameName(q.game_name))} · ${q.hours_at_review}h · ${escHtml(q.aspect_name)}</span>` +
        `<div style="margin-top:4px;">${escHtml(clip)}</div>` +
        `</div>`
      );
    })
    .join("");
}

function setRagPreset(aid, question) {
  document.getElementById("rag-appid").value = aid;
  document.getElementById("rag-question").value = question;
  runRagBrief();
}

async function runRagBrief() {
  const payload = {
    appid: document.getElementById("rag-appid").value || "2246340",
    language: "ALL",
    question: document.getElementById("rag-question").value,
  };
  let res;
  if (window.__OFFLINE_BUNDLE) {
    res = window.__OFFLINE_BUNDLE.sampleRag;
  } else {
    res = await fetchJSON("/api/rag_brief", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
  }

  const modeLabel = String(res.llm_mode || "").startsWith("llm_api") ? "大模型增强" : "实数溯源引擎";
  document.getElementById("rag-mode-badge").textContent = modeLabel;
  document.getElementById("rag-latency-badge").textContent = `耗时 ${res.latency_ms} ms`;
  document.getElementById("rag-brief-output").innerHTML = renderBriefMarkdown(res.brief_markdown || "");
  document.getElementById("rag-quotes-box").innerHTML = (res.top_quotes || [])
    .slice(0, 3)
    .map((q, i) => {
      const txt = String(q.review_text || "");
      const clip = txt.length > 105 ? txt.slice(0, 105) + "…" : txt;
      return (
        `<div class="quote-card">` +
        `<span class="badge badge-red">[原引 #${i + 1}]</span>` +
        `<span class="badge badge-teal">${escHtml(q.language)} · ${q.hours_at_review}h · ${escHtml(q.aspect_name)}</span>` +
        (q.is_churned ? `<span class="badge badge-amber">已弃坑</span>` : "") +
        `<div style="margin-top:4px;">${escHtml(clip)}</div>` +
        `</div>`
      );
    })
    .join("");
}

document.addEventListener("DOMContentLoaded", bootstrap);
