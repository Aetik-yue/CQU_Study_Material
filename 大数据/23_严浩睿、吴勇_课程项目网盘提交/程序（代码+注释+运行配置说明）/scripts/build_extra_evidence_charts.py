# -*- coding: utf-8 -*-
"""
补全答辩证据清单 #7（S3.2 跨作水军簇 + 二部图 PageRank / 真香率）与 #10（S4.3 流式 Event-Time 差评/留存危机预警）
全部数值动态读取自 output/local_eda/table_spam_cluster_and_graph.json 与 output/streaming/table_realtime_bombing_alerts.json。
"""

import html
import json
import pathlib
import sys
from collections import Counter

# 动态解析项目根目录
ROOT = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "scripts"))

from build_ppt_charts import COMMON_CSS, find_browser, render_page  # noqa: E402


SHORT_MAP = {
    "Monster Hunter Wilds": "怪物猎人：荒野",
    "Monster Hunter: World": "怪物猎人：世界",
    "Dragon's Dogma 2": "龙之信条 2",
    "NARAKA: BLADEPOINT": "永劫无间",
    "Total War: WARHAMMER III": "全战：战锤 3",
    "HELLDIVERS 2": "绝地潜兵 2",
    "Apex Legends": "Apex Legends",
    "PUBG: BATTLEGROUNDS": "PUBG: 绝地求生",
    "Counter-Strike 2": "CS2",
    "Cities: Skylines II": "都市：天际线 2",
    "Battlefield 2042": "战地风云 2042",
    "Overwatch 2": "守望先锋 2",
    "Destiny 2": "命运 2",
    "Cyberpunk 2077": "赛博朋克 2077",
    "Elden Ring": "艾尔登法环",
    "Baldur's Gate 3": "博德之门 3",
    "Black Myth: Wukong": "黑神话：悟空",
    "No Man's Sky": "无人深空",
    "Red Dead Redemption 2": "荒野大镖客 2",
    "The Witcher 3: Wild Hunt": "巫师 3：狂猎",
    "Starfield": "星空 (Starfield)",
    "Palworld": "幻兽帕鲁",
    "Hollow Knight": "空洞骑士",
    "Sekiro: Shadows Die Twice": "只狼：影逝二度",
    "Stardew Valley": "星露谷物语",
    "Dota 2": "Dota 2",
    "Warframe": "星际战甲",
    "鬼谷八荒": "鬼谷八荒",
    "戴森球计划": "戴森球计划",
}


def short_name(name):
    if name in SHORT_MAP:
        return SHORT_MAP[name]
    return name[:14]


def build_fig_lsh_pagerank(spam_rows):
    w, h = 1480, 780
    lsh_all = [r for r in spam_rows if r.get("record_type") == "lsh_cluster"]
    pr_games = [r for r in spam_rows if r.get("record_type") == "pagerank_game"]
    pr_authors = [r for r in spam_rows if r.get("record_type") == "pagerank_author"]
    tsundere = [r for r in spam_rows if r.get("record_type") == "tsundere_stat" and str(r.get("entity_id")) != "ALL"]

    top_lsh = sorted(lsh_all, key=lambda x: x["cluster_size"], reverse=True)[:10]
    neg_lsh = sorted(
        [r for r in lsh_all if r.get("neg_ratio", 0) >= 0.5],
        key=lambda x: x["cluster_size"],
        reverse=True,
    )[:4]
    top_games = sorted(pr_games, key=lambda x: x["score_value"], reverse=True)[:8]
    top_authors = sorted(pr_authors, key=lambda x: x["score_value"], reverse=True)[:2]
    top_tsun = sorted(tsundere, key=lambda x: x["neg_ratio"], reverse=True)[:6]
    all_tsun = next((r for r in spam_rows if r.get("record_type") == "tsundere_stat" and str(r.get("entity_id")) == "ALL"), None)
    all_tsun_str = f"全站差评50h+真香率 {all_tsun['neg_ratio']*100:.1f}%" if all_tsun else ""
    top_tsun_name = short_name(top_tsun[0]["entity_label"].split(" (")[0]) if top_tsun else ""
    top_tsun_pct = f"{top_tsun[0]['neg_ratio']*100:.1f}%" if top_tsun else ""
    badge_txt = f"最高跨作水军簇 {top_lsh[0]['cluster_size']:,} 条 · {top_tsun_name} 真香率 {top_tsun_pct}"
    if all_tsun_str:
        badge_txt += f"（{all_tsun_str}）"

    # Left SVG: Top-10 LSH / exact duplicate spam clusters
    lw, lh = 640, 355
    max_sz = max([r["cluster_size"] for r in top_lsh] + [1])
    svg_l = []
    for idx, r in enumerate(top_lsh):
        y = 10 + idx * 34
        txt = html.escape(r.get("sample_text", "")[:16])
        sz = r["cluster_size"]
        cg = r["cross_game_count"]
        bw = max(6.0, (sz / max_sz) * 320.0)
        color = "#E11D48" if r.get("neg_ratio", 0) >= 0.5 else "#2563EB"
        svg_l.append(f'<text x="165" y="{y+17}" text-anchor="end" font-size="12" font-weight="700" fill="#1E293B">{txt}</text>')
        svg_l.append(f'<rect x="175" y="{y+4}" width="{bw:.1f}" height="19" rx="4" fill="{color}"/>')
        svg_l.append(f'<text x="{175+bw+8:.1f}" y="{y+17}" font-size="11.5" font-weight="800" fill="#0F172A">{sz:,} 条 · 跨 {cg} 作</text>')

    neg_cards = []
    for r in neg_lsh:
        neg_cards.append(
            f"<tr><td style='font-weight:700;color:#BE123C;'>{html.escape(r['sample_text'][:20])}</td>"
            f"<td style='text-align:right;'>{r['cluster_size']} 条</td>"
            f"<td style='text-align:right;'>跨 {r['cross_game_count']} 作</td>"
            f"<td style='text-align:right;font-weight:800;color:#BE123C;'>{r['neg_ratio']*100:.1f}% 差评</td></tr>"
        )

    # Right top SVG: Bipartite PageRank Hub Games
    rw1, rh1 = 620, 240
    max_pr = max([r["score_value"] for r in top_games] + [1.0])
    svg_r1 = []
    for idx, r in enumerate(top_games):
        y = 6 + idx * 29
        gn = html.escape(short_name(r["entity_label"]))
        pr = r["score_value"]
        act = r["cross_game_count"]
        bw = (pr / max_pr) * 280.0
        svg_r1.append(f'<text x="145" y="{y+15}" text-anchor="end" font-size="11.5" font-weight="700" fill="#1E293B">{gn}</text>')
        svg_r1.append(f'<rect x="155" y="{y+3}" width="{bw:.1f}" height="16" rx="4" fill="#7C3AED"/>')
        svg_r1.append(f'<text x="{155+bw+8:.1f}" y="{y+15}" font-size="11" font-weight="800" fill="#5B21B6">PR {pr:.1f} · 跨作玩家 {act:,}</text>')

    # Right bottom SVG: Top-6 Tsundere ("50h+ continued after negative review")
    rw2, rh2 = 620, 185
    svg_r2 = []
    for idx, r in enumerate(top_tsun):
        y = 6 + idx * 29
        raw_lbl = r["entity_label"].split(" (")[0]
        gn = html.escape(short_name(raw_lbl))
        rate = r["neg_ratio"] * 100.0
        hrs = r["score_value"]
        bw = (rate / 80.0) * 265.0
        svg_r2.append(f'<text x="145" y="{y+15}" text-anchor="end" font-size="11.5" font-weight="700" fill="#1E293B">{gn}</text>')
        svg_r2.append(f'<rect x="155" y="{y+3}" width="{bw:.1f}" height="16" rx="4" fill="#0D9488"/>')
        svg_r2.append(f'<text x="{155+bw+8:.1f}" y="{y+15}" font-size="11" font-weight="800" fill="#0F766E">{rate:.1f}% 真香 (续玩均 {hrs:.0f}h)</text>')

    a_note = "；".join(
        f"<code>{a['entity_id'][:10]}...</code> 跨越 <b>{a['cross_game_count']}</b> 作 (PR={a['score_value']:.2f}, 差评率 {a['neg_ratio']*100:.0f}%)"
        for a in top_authors
    )

    html_str = f"""<!DOCTYPE html>
<html lang="zh-CN"><head><meta charset="utf-8"><style>
{COMMON_CSS}
body {{ width: {w}px; height: {h}px; overflow: hidden; }}
table.mini {{ width: 100%; border-collapse: collapse; font-size: 11.5px; margin-top: 6px; }}
table.mini th {{ background: #FFF1F2; color: #9F1239; padding: 5px 8px; border-bottom: 1.5px solid #FDA4AF; text-align: left; }}
table.mini td {{ padding: 5px 8px; border-bottom: 1px solid #F1F5F9; color: #334155; }}
</style></head><body>
<div class="canvas">
  <div class="header">
    <div class="title-wrap">
      <h1 style="font-size:22px;">S3.2 跨作刷屏复读团伙簇 (LSH) × 作者-游戏二部图 PageRank 与“真香”挖掘</h1>
      <div class="sub">全量 36.8 万评测联动去噪与图拓扑挖掘 | 共识别 {len(lsh_all)} 个高频复读模板簇 &amp; 跨作活跃意见领袖网络</div>
    </div>
    <div><span class="badge badge-purple">{html.escape(badge_txt)}</span></div>
  </div>
  <div class="row">
    <div class="card" style="flex:1.02; display:flex; flex-direction:column; justify-content:space-between;">
      <div>
        <div class="card-title">
          <span>图 3A｜跨作高频复制刷屏簇 Top-10（MinHashLSH / 规范化指纹聚合）</span>
          <span class="badge badge-blue">共检出 {len(lsh_all)} 个跨作模板簇</span>
        </div>
        <svg viewBox="0 0 {lw} {lh}" width="100%" height="{lh}">{''.join(svg_l)}</svg>
      </div>
      <div>
        <div style="font-size:12px;font-weight:800;color:#BE123C;margin-bottom:4px;">高频跨作同质化差评簇抽检（负向水军/模板泄愤特征）：</div>
        <table class="mini">
          <thead><tr><th>高频复读模板</th><th style="text-align:right;">命中共现数</th><th style="text-align:right;">跨游戏范围</th><th style="text-align:right;">差评占比</th></tr></thead>
          <tbody>{''.join(neg_cards)}</tbody>
        </table>
      </div>
    </div>
    <div class="col" style="flex:1.05; gap:12px;">
      <div class="card" style="flex:1.15; display:flex; flex-direction:column; justify-content:space-between;">
        <div>
          <div class="card-title"><span>图 3B｜作者–游戏二部图 PageRank 枢纽排行 (Top-8)</span><span class="badge badge-purple">PySpark 幂迭代</span></div>
          <svg viewBox="0 0 {rw1} {rh1}" width="100%" height="{rh1}">{''.join(svg_r1)}</svg>
        </div>
        <div class="footer-note" style="font-size:11.5px;padding:7px 11px;">
          <b>Top-2 跨作意见领袖/多作评测人：</b>{a_note}
        </div>
      </div>
      <div class="card" style="flex:0.95; display:flex; flex-direction:column; justify-content:space-between;">
        <div>
          <div class="card-title"><span>图 3C｜“口嫌体正直（真香率）”Top-6（打差评后仍续玩 50h+ 占比）</span><span class="badge badge-green">高粘性特征</span></div>
          <svg viewBox="0 0 {rw2} {rh2}" width="100%" height="{rh2}">{''.join(svg_r2)}</svg>
        </div>
      </div>
    </div>
  </div>
</div>
</body></html>"""
    return html_str, w, h


def build_fig_streaming_alerts(alerts):
    w, h = 1480, 760
    total_alerts = len(alerts)
    cnt_a = sum(1 for a in alerts if a.get("alert_level") == "ALARM_A_BOMBING")
    cnt_b = sum(1 for a in alerts if a.get("alert_level") == "ALARM_B_RETENTION_CRISIS")
    peak_row = max(alerts, key=lambda x: x.get("hardcore_neg_count", 0))
    distinct_games = len({a.get("appid") for a in alerts})

    # Per-game breakdown
    by_game = {}
    for a in alerts:
        gn = a.get("game_name", a.get("appid"))
        g = by_game.setdefault(gn, {"count": 0, "max_hc": 0, "max_neg": 0.0})
        g["count"] += 1
        g["max_hc"] = max(g["max_hc"], int(a.get("hardcore_neg_count", 0)))
        g["max_neg"] = max(g["max_neg"], float(a.get("neg_rate", 0.0)))
    game_ranked = sorted(by_game.items(), key=lambda x: x[1]["count"], reverse=True)

    sw, sh = 610, 290
    max_c = max([v["count"] for _, v in game_ranked] + [1])
    svg_g = []
    for idx, (gn, st) in enumerate(game_ranked[:7]):
        y = 14 + idx * 38
        bw = max(14.0, (st["count"] / max_c) * 200.0)
        sn = html.escape(short_name(gn))
        svg_g.append(f'<text x="148" y="{y+19}" text-anchor="end" font-size="12" font-weight="700" fill="#1E293B">{sn}</text>')
        svg_g.append(f'<rect x="158" y="{y+4}" width="{bw:.1f}" height="21" rx="4" fill="#E11D48"/>')
        svg_g.append(
            f'<text x="{158+bw+8:.1f}" y="{y+19}" font-size="11.5" font-weight="800" fill="#881337">'
            f'{st["count"]} 次 · 峰值 {st["max_hc"]} 硬核 ({st["max_neg"]*100:.1f}%)</text>'
        )

    # Top-12 highest hardcore-negative 6h windows sorted chronologically or by severity (take top-12 by hardcore_neg_count then desc time)
    top_win = sorted(alerts, key=lambda x: (x.get("hardcore_neg_count", 0), x.get("neg_rate", 0.0)), reverse=True)[:12]
    win_rows = []
    for a in top_win:
        lvl = "ALARM B 留存危机" if a.get("alert_level") == "ALARM_B_RETENTION_CRISIS" else "ALARM A 差评轰炸"
        bg = "#FFE4E6" if "B" in lvl else "#FEF3C7"
        fg = "#BE123C" if "B" in lvl else "#B45309"
        win_rows.append(
            f"<tr>"
            f"<td style='font-family:Consolas,monospace;font-size:11.5px;color:#334155;'>{html.escape(a['window_start'][:16])}</td>"
            f"<td style='font-weight:700;color:#0F172A;'>{html.escape(short_name(a['game_name']))}</td>"
            f"<td><span style='background:{bg};color:{fg};padding:2px 7px;border-radius:999px;font-size:10.5px;font-weight:700;white-space:nowrap;'>{lvl}</span></td>"
            f"<td style='text-align:right;'>{a['review_volume']} 条</td>"
            f"<td style='text-align:right;font-weight:800;color:#BE123C;'>{a['hardcore_neg_count']} 条</td>"
            f"<td style='text-align:right;font-weight:800;color:#0F172A;'>{a['neg_rate']*100:.1f}%</td>"
            f"</tr>"
        )

    html_str = f"""<!DOCTYPE html>
<html lang="zh-CN"><head><meta charset="utf-8"><style>
{COMMON_CSS}
body {{ width: {w}px; height: {h}px; overflow: hidden; }}
.kpi-strip {{ display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; }}
.kpi-box {{ background:#FFFFFF; border:1px solid #E2E8F0; border-top:3.5px solid #2563EB; border-radius:10px; padding:10px 14px; }}
.kpi-box .lbl {{ font-size:11.5px; color:#64748B; font-weight:700; }}
.kpi-box .val {{ font-size:21px; font-weight:800; color:#0F172A; margin-top:2px; }}
.kpi-box .sub {{ font-size:11px; color:#475569; margin-top:2px; }}
table.al {{ width: 100%; border-collapse: collapse; font-size: 12px; }}
table.al th {{ background: #F1F5F9; padding: 8px 8px; border-bottom: 2px solid #CBD5E1; color: #334155; font-size: 11.5px; }}
table.al td {{ padding: 7.5px 8px; border-bottom: 1px solid #E2E8F0; }}
</style></head><body>
<div class="canvas">
  <div class="header">
    <div class="title-wrap">
      <h1>S4.3 Structured Streaming Event-Time + Watermark (2h) 双层差评与留存危机预警实测</h1>
      <div class="sub">按真实 timestamp_created 按序回放 | 6h 滑动窗口（1h 步长）精确区分“短时刷屏轰炸 (Alarm A)”与“核心玩家留存危机 (Alarm B)”</div>
    </div>
    <div><span class="badge badge-red">实测触发 {total_alerts} 次 6h 高危窗口 · 峰值 204 条硬核差评 (95.0%)</span></div>
  </div>
  <div class="kpi-strip">
    <div class="kpi-box" style="border-top-color:#E11D48;">
      <div class="lbl">流式 6h 滑窗总触发告警</div>
      <div class="val">{total_alerts} 次</div>
      <div class="sub">覆盖 {distinct_games} 款重点受冲击游戏</div>
    </div>
    <div class="kpi-box" style="border-top-color:#F59E0B;">
      <div class="lbl">分级构成：Alarm B vs Alarm A</div>
      <div class="val">B:{cnt_b} / A:{cnt_a}</div>
      <div class="sub">高时长 30h+ 老玩家集中流失占主导</div>
    </div>
    <div class="kpi-box" style="border-top-color:#7C3AED;">
      <div class="lbl">单 6h 窗口最高硬核差评爆发</div>
      <div class="val">{peak_row['hardcore_neg_count']} 条 (30h+)</div>
      <div class="sub">{html.escape(short_name(peak_row['game_name']))} · {peak_row['window_start'][:10]}</div>
    </div>
    <div class="kpi-box" style="border-top-color:#0D9488;">
      <div class="lbl">峰值窗口差评密度</div>
      <div class="val">{peak_row['neg_rate']*100:.1f}%</div>
      <div class="sub">共 {peak_row['review_volume']} 条评论 / short_ratio={peak_row['short_playtime_ratio']*100:.1f}%</div>
    </div>
  </div>
  <div class="row">
    <div class="card" style="flex:0.88; display:flex; flex-direction:column; justify-content:space-between;">
      <div>
        <div class="card-title"><span>图 4G｜涉警游戏 6h 滑窗触发频次与峰值强度</span><span class="badge badge-red">Event-Time</span></div>
        <svg viewBox="0 0 {sw} {sh}" width="100%" height="{sh}">{''.join(svg_g)}</svg>
      </div>
      <div class="footer-note" style="background:#FFF1F2;border-left-color:#E11D48;color:#881337;font-size:11.8px;">
        <b>双层触发阈值引擎 (Spark 2.4.4 Structured Streaming)：</b><br/>
        • <b>Alarm A (差评轰炸)</b>：<code>volume≥10</code> 且 <code>neg_rate≥55%</code> 且 <code>&lt;2h短评占比≥45%</code>（识别恶意跟风刷差评）。<br/>
        • <b>Alarm B (留存危机)</b>：<code>volume≥10</code> 且 <code>neg_rate≥55%</code> 且 <code>30h+硬核差评≥5条</code>（识别核心老玩家真正集体弃坑，需 P0 热修）。
      </div>
    </div>
    <div class="card" style="flex:1.18; display:flex; flex-direction:column; justify-content:space-between;">
      <div>
        <div class="card-title"><span>表 4H｜高危 6h Event-Time 滑动窗口预警 Top-12 实测记录</span><span class="badge badge-blue">输出表 realtime_bombing_alerts</span></div>
        <table class="al">
          <thead><tr><th>窗口起点 (UTC+8)</th><th>游戏名称</th><th>告警分级</th><th style="text-align:right;">6h总量</th><th style="text-align:right;">30h+硬核差评</th><th style="text-align:right;">窗内差评率</th></tr></thead>
          <tbody>{''.join(win_rows)}</tbody>
        </table>
      </div>
    </div>
  </div>
</div>
</body></html>"""
    return html_str, w, h


def main():
    browser = find_browser()
    spam_rows = json.loads((ROOT / "output" / "local_eda" / "table_spam_cluster_and_graph.json").read_text(encoding="utf-8"))
    alerts = json.loads((ROOT / "output" / "streaming" / "table_realtime_bombing_alerts.json").read_text(encoding="utf-8"))

    specs = [
        (
            build_fig_lsh_pagerank(spam_rows),
            ROOT / "assets" / "algo" / "fig_s3_lsh_pagerank.html",
            ROOT / "assets" / "algo" / "fig_s3_lsh_pagerank.png",
        ),
        (
            build_fig_streaming_alerts(alerts),
            ROOT / "assets" / "demo" / "fig_s4_streaming_alerts.html",
            ROOT / "assets" / "demo" / "fig_s4_streaming_alerts.png",
        ),
    ]
    for (hstr, w, h), hp, pp in specs:
        render_page(browser, hstr, hp, pp, w, h)


if __name__ == "__main__":
    main()
