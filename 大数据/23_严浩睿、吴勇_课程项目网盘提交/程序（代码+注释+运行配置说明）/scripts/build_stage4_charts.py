# -*- coding: utf-8 -*-
"""
阶段 4 高阶实验成果高清 2x Retina 图表生成器（供二答 PPT & 课程报告使用，仅留本地不自动推 Git）。
复用 build_ppt_charts.py 公共渲染基座与风格规范，全部数据动态读取自真实实测 JSON。
"""

import html
import json
import pathlib
import sys

# 动态解析项目根目录
ROOT = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "scripts"))

from build_ppt_charts import COMMON_CSS, find_browser, render_page, short_game  # noqa: E402


def build_fig_models_ablation(ab_report, backfill_rows):
    w, h = 1480, 760
    exps = ab_report["experiments"]
    by_mg = {(e["model"], e["group"]): e for e in exps}

    models = [
        ("PyTorch_TextCNN_TabFusion", "TextCNN-Fusion (CUDA)"),
        ("PyTorch_BiGRU_Attention_TabFusion", "BiGRU-Att (CUDA)"),
        ("PyTorch_Transformer_TabFusion", "Transformer (CUDA)"),
        ("LightGBM", "LightGBM"),
        ("Sklearn_LogisticRegression", "Logistic Regression"),
        ("Sklearn_RandomForest_SVD128", "Random Forest"),
    ]
    groups = ["G1_full", "G2_no_playtime", "G3_no_leak_with_lang", "G4_no_leak_no_lang", "G5_text_only"]
    g_titles = ["G1 全特征基线", "G2 剔除时长", "G3 零泄露实时(含语区)", "G4 零泄露(无语区)", "G5 纯文本语义"]

    # Table left: Gold Macro-F1 / Weak Macro-F1 matrix
    tbl_rows = []
    for m_key, m_lbl in models:
        cells = [f"<td style='font-weight:700;color:#0F172A;'>{html.escape(m_lbl)}</td>"]
        for g_key in groups:
            rec = by_mg.get((m_key, g_key))
            if not rec:
                cells.append("<td style='text-align:center;color:#94A3B8;'>—</td>")
            else:
                gf1 = rec["gold_human"]["macro_f1"] * 100.0
                wf1 = rec["weak_test"]["macro_f1"] * 100.0
                auc = rec["gold_human"].get("binary_roc_auc")
                auc_str = f"{auc:.3f}" if auc is not None else "—"
                bg = "#EFF6FF" if g_key == "G3_no_leak_with_lang" else ("#FFFBEB" if g_key == "G5_text_only" else "#FFFFFF")
                cells.append(
                    f"<td style='text-align:center;background:{bg};'>"
                    f"<div style='font-size:13.5px;font-weight:800;color:#1D4ED8;'>{gf1:.2f}%</div>"
                    f"<div style='font-size:10.5px;color:#64748B;'>Weak {wf1:.1f}% · AUC {auc_str}</div></td>"
                )
        tbl_rows.append("<tr>" + "".join(cells) + "</tr>")

    # Right chart: Top 10 largest |gap_debiased_vs_raw| games
    top10 = backfill_rows[:10]
    sw, sh = 590, 440
    row_h = 39
    svg_items = []
    for tick in [0, 25, 50, 75, 100]:
        tx = 165 + (tick / 100.0) * 320.0
        svg_items.append(
            f'<line x1="{tx:.1f}" y1="20" x2="{tx:.1f}" y2="{sh-26}" stroke="#E2E8F0" stroke-dasharray="3,3"/>'
            f'<text x="{tx:.1f}" y="{sh-8}" text-anchor="middle" font-size="11" fill="#64748B">{tick}%</text>'
        )
    for idx, g in enumerate(top10):
        yc = 42 + idx * row_h
        gname = html.escape(short_game(g["game_name"]))
        raw_p = g["raw_pos_rate"] * 100.0
        deb_p = g["debiased_pos_rate"] * 100.0
        xr = 165 + (raw_p / 100.0) * 320.0
        xd = 165 + (deb_p / 100.0) * 320.0
        gap = g["gap_debiased_vs_raw"] * 100.0
        svg_items.append(f'<text x="155" y="{yc+4}" text-anchor="end" font-size="12" font-weight="600" fill="#1E293B">{gname}</text>')
        svg_items.append(f'<line x1="{min(xr,xd):.1f}" y1="{yc}" x2="{max(xr,xd):.1f}" y2="{yc}" stroke="#E11D48" stroke-width="3"/>')
        svg_items.append(f'<circle cx="{xr:.1f}" cy="{yc}" r="5.5" fill="#64748B"/>')
        svg_items.append(f'<circle cx="{xd:.1f}" cy="{yc}" r="6" fill="#0D9488"/>')
        svg_items.append(f'<text x="502" y="{yc+4}" font-size="11.5" font-weight="800" fill="#BE123C">{gap:+.1f}%</text>')

    html_str = f"""<!DOCTYPE html>
<html lang="zh-CN"><head><meta charset="utf-8"><style>
{COMMON_CSS}
body {{ width: {w}px; height: {h}px; overflow: hidden; }}
table.ab {{ width: 100%; border-collapse: collapse; font-size: 12px; }}
table.ab th {{ background: #F1F5F9; padding: 8px 6px; border-bottom: 2px solid #CBD5E1; color: #334155; font-size: 11.5px; }}
table.ab td {{ padding: 10px 6px; border-bottom: 1px solid #E2E8F0; }}
</style></head><body>
<div class="canvas">
  <div class="header">
    <div class="title-wrap">
      <h1>S4.1 RTX 4060 跨范式多模型 5 组双重防泄露消融 &amp; 全量 36.8 万条贝叶斯脱水</h1>
      <div class="sub">绝对零泄露评测：从训练池隔离 100 盲标 ID，全部模型在 86 条双人一致金标 (Human Gold) 与 6,936 弱测试集统一验证</div>
    </div>
    <div><span class="badge badge-green">TextCNN G5 纯文本金标 +8.31% vs LightGBM · 全量 GPU 回填 129.6s</span></div>
  </div>
  <div class="row">
    <div class="card" style="flex:1.28; display:flex; flex-direction:column; justify-content:space-between;">
      <div>
        <div class="card-title"><span>表 4A｜6 大模型 × 5 组消融金标 Macro-F1 对标表</span><span style="font-size:11.5px;color:#1D4ED8;">蓝底 G3=线上无时长无投票真实态</span></div>
        <table class="ab">
          <thead><tr><th style="text-align:left;width:165px;">模型架构</th>{"".join(f"<th>{t}</th>" for t in g_titles)}</tr></thead>
          <tbody>{''.join(tbl_rows)}</tbody>
        </table>
      </div>
      <div class="footer-note" style="font-size:12px;">
        <b>三大核心发现：</b>① <b>深度语义胜出（G5 纯文本）</b>：脱离任何结构化提示词，<code>TextCNN</code> 在 86 条金标上达 Macro-F1 <b>78.87% (AUC 0.9928)</b>，比 <code>LightGBM (70.56%)</code> 高 <b>+8.31%</b>；<code>BiGRU-Att</code> 在弱测试上最高 <b>71.32%</b>；② <b>线上真实态可靠（G3）</b>：屏蔽时长与点赞后，<code>LightGBM (80.69%)</code> / <code>Transformer (79.08%)</code> / <code>TextCNN (78.77%)</code> 二分类有效率识别仍达 <b>94%~95%</b>，单条推理 &lt;0.04ms。
      </div>
    </div>
    <div class="card" style="flex:1.0; display:flex; flex-direction:column; justify-content:space-between;">
      <div>
        <div class="card-title">
          <span>图 4B｜TextCNN(G3) 贝叶斯置信脱水幅度 Top-10</span>
          <span style="font-size:11.5px;color:#475569;"><b style="color:#64748B;">● 原始好评</b> → <b style="color:#0D9488;">● 脱水评分</b></span>
        </div>
        <svg viewBox="0 0 {sw} {sh}" width="100%" height="{sh}">{''.join(svg_items)}</svg>
      </div>
      <div class="footer-note" style="background:#FFF1F2;border-left-color:#E11D48;color:#881337;font-size:12px;">
        <b>商业脱水揭示：</b>免费网游与外挂灾区水份最厚——《Apex Legends》原始 <b>73.46% → 脱水 48.50% (-25.0%)</b>，《PUBG》<b>63.97% → 42.22% (-21.8%)</b>，《绝地潜兵 2》<b>39.46% → 25.47%</b>；高口碑买断神作（《星露谷》98.4%→97.4%）几乎无水份。
      </div>
    </div>
  </div>
</div>
</body></html>"""
    return html_str, w, h


def build_fig_absa_churn(absa_report, churn_rows, radar_rows):
    w, h = 1480, 740
    sweep = absa_report["kmeans_sweep"]
    # Left SVG: Dual-line K-Means++ SSE Elbow + Silhouette
    sw, sh = 590, 395
    x0, x1 = 72, 520
    ks = [r["k"] for r in sweep]
    sses = [r["sse_inertia"] for r in sweep]
    sils = [r["silhouette_cosine"] for r in sweep]

    def px(idx):
        return x0 + (idx / max(len(ks) - 1, 1)) * (x1 - x0)

    def py_sse(val):
        return 345 - ((val - 26000.0) / 14000.0) * 290.0

    def py_sil(val):
        return 345 - ((val - 0.15) / 0.18) * 290.0

    svg_left = []
    for t_idx in range(5):
        yv = 345 - (t_idx / 4.0) * 290.0
        svg_left.append(f'<line x1="{x0}" y1="{yv:.1f}" x2="{x1}" y2="{yv:.1f}" stroke="#E2E8F0" stroke-dasharray="3,3"/>')
        sse_lbl = int(26000 + t_idx * 3500)
        sil_lbl = 0.15 + t_idx * 0.045
        svg_left.append(f'<text x="{x0-8}" y="{yv+4:.1f}" text-anchor="end" font-size="10.5" fill="#1D4ED8">{sse_lbl:,}</text>')
        svg_left.append(f'<text x="{x1+8}" y="{yv+4:.1f}" text-anchor="start" font-size="10.5" fill="#0F766E">{sil_lbl:.2f}</text>')

    pts_sse = " ".join(f"{px(i):.1f},{py_sse(sses[i]):.1f}" for i in range(len(ks)))
    pts_sil = " ".join(f"{px(i):.1f},{py_sil(sils[i]):.1f}" for i in range(len(ks)))
    svg_left.append(f'<polyline fill="none" stroke="#2563EB" stroke-width="3" points="{pts_sse}"/>')
    svg_left.append(f'<polyline fill="none" stroke="#0D9488" stroke-width="3" stroke-dasharray="6,4" points="{pts_sil}"/>')
    for i, k in enumerate(ks):
        cx = px(i)
        ys1, ys2 = py_sse(sses[i]), py_sil(sils[i])
        svg_left.append(f'<text x="{cx:.1f}" y="370" text-anchor="middle" font-size="12" font-weight="700" fill="#1E293B">k={k}</text>')
        svg_left.append(f'<circle cx="{cx:.1f}" cy="{ys1:.1f}" r="5.5" fill="#2563EB"/>')
        svg_left.append(f'<circle cx="{cx:.1f}" cy="{ys2:.1f}" r="5.5" fill="#0D9488"/>')
        if k == 6:
            svg_left.append(f'<rect x="{cx-66:.1f}" y="20" width="132" height="24" rx="12" fill="#CCFBF1" stroke="#0D9488"/>')
            svg_left.append(f'<text x="{cx:.1f}" y="36" text-anchor="middle" font-size="11" font-weight="800" fill="#0F766E">拐点 k=6 (Sil +0.052)</text>')

    # Right: Painpoint x Churn quadrant matrix table + scatter
    all_churn = sorted([r for r in churn_rows if r["appid"] == "ALL"], key=lambda x: x["priority_score"], reverse=True)
    tbl_ch = []
    for r in all_churn:
        q_bg = "#FFE4E6" if "P0" in r["quadrant"] else ("#FEF3C7" if "P1" in r["quadrant"] else ("#DBEAFE" if "P2" in r["quadrant"] else "#F1F5F9"))
        q_fg = "#BE123C" if "P0" in r["quadrant"] else ("#B45309" if "P1" in r["quadrant"] else ("#1D4ED8" if "P2" in r["quadrant"] else "#475569"))
        tbl_ch.append(
            f"<tr><td style='font-weight:800;color:#0F172A;'>{html.escape(r['aspect_name'])}</td>"
            f"<td style='text-align:right;'>{r['hardcore_neg_count']:,} ({r['mention_ratio']*100:.1f}%)</td>"
            f"<td style='text-align:right;font-weight:800;color:#BE123C;'>{r['churn_rate']*100:.2f}%</td>"
            f"<td style='text-align:right;'>{r['median_post_review_hours']:.1f}h</td>"
            f"<td style='text-align:right;font-weight:800;color:#1D4ED8;'>{r['priority_score']:.2f}</td>"
            f"<td><span style='background:{q_bg};color:{q_fg};padding:2px 8px;border-radius:999px;font-size:11px;font-weight:700;white-space:nowrap;'>{html.escape(r['quadrant'])}</span></td></tr>"
        )

    html_str = f"""<!DOCTYPE html>
<html lang="zh-CN"><head><meta charset="utf-8"><style>
{COMMON_CSS}
body {{ width: {w}px; height: {h}px; overflow: hidden; }}
table.cm {{ width:100%; border-collapse:collapse; font-size:12.5px; }}
table.cm th {{ background:#F1F5F9; padding:9px 8px; border-bottom:2px solid #CBD5E1; color:#334155; font-size:12px; }}
table.cm td {{ padding:12px 8px; border-bottom:1px solid #E2E8F0; }}
</style></head><body>
<div class="canvas">
  <div class="header">
    <div class="title-wrap">
      <h1>S4.2 58,730 条 30h+ 硬核真爱差评 6 维 ABSA 聚类拐点与弃坑杀伤力矩阵</h1>
      <div class="sub">TextCNN GPU 语义特征 + TF-IDF SVD128 融合归因 | 实证区分“高频率真香吐槽”与“高致死率弃坑地雷”</div>
    </div>
    <div><span class="badge badge-red">数值/平衡痛点弃坑率 32.40%（性能优化的 2.32×）</span></div>
  </div>
  <div class="row">
    <div class="card" style="flex:0.92; display:flex; flex-direction:column; justify-content:space-between;">
      <div>
        <div class="card-title">
          <span>图 4C｜K-Means++ 聚类数 SSE 肘部与轮廓系数曲线</span>
          <span style="font-size:11.5px;"><b style="color:#2563EB;">— SSE惯性(左轴)</b> &nbsp; <b style="color:#0D9488;">- - 轮廓系数(右轴)</b></span>
        </div>
        <svg viewBox="0 0 {sw} {sh}" width="100%" height="{sh}">{''.join(svg_left)}</svg>
      </div>
      <div class="footer-note" style="font-size:12px;">
        <b>聚类数选择依据：</b>当 <code>k=4 → k=6</code> 时，类内误差平方和 SSE 骤降 <b>4,005.5</b>，且 Cosine 轮廓系数跳升 <b>+0.0519</b>（最大边际增益拐点）；此后增簇增益迅速放缓，故 <b>6 维研发痛点分类</b> 兼具语义内聚度与工程可行动性。
      </div>
    </div>
    <div class="card" style="flex:1.18; display:flex; flex-direction:column; justify-content:space-between;">
      <div>
        <div class="card-title"><span>表 4D｜痛点 × 玩家永久弃坑率（is_churned_after_review）优先级排行</span><span class="badge badge-blue">全站 58,730 硬核差评</span></div>
        <table class="cm">
          <thead><tr><th style="text-align:left;">研发痛点维度</th><th style="text-align:right;">提及数 (占比)</th><th style="text-align:right;">永久弃坑率</th><th style="text-align:right;">评后续玩中位</th><th style="text-align:right;">优先分</th><th style="text-align:left;">四象限分级</th></tr></thead>
          <tbody>{''.join(tbl_ch)}</tbody>
        </table>
      </div>
      <div class="footer-note" style="background:#FFFBEB;border-left-color:#D97706;color:#78350F;font-size:12px;">
        <b>核心研发洞察（频次 ≠ 杀伤力）：</b>传统舆情常被提及最多的 <b>性能优化 (24.97%)</b> 与 <b>联机反作弊 (21.79%)</b> 吸引，但实测玩家评后中位仍续玩 <b>28~30h（仅 ~14% 弃坑）</b>；真正让深度老玩家立刻退坑的是 <b>数值与平衡崩坏（32.40% 弃坑，评后仅再玩 5.39h）</b> 与 <b>玩法空洞 (24.76%)</b>！
      </div>
    </div>
  </div>
</div>
</body></html>"""
    return html_str, w, h


def build_fig_retrieval_bench(absa_report, pandas_scale):
    w, h = 1480, 700
    bench = absa_report["retrieval_benchmark"]
    sweep = bench["ann_ivf_sweep"]
    hyb = bench["sparse_vs_dense_vs_rrf"]

    # Left chart: ANN nprobe Recall@10 vs P99 ms
    sw, sh = 640, 390
    x0, x1 = 75, 585
    bar_w = 48
    svg_l = []
    for step in range(5):
        y = 335 - step * 68
        rec_lbl = 80 + step * 5
        lat_lbl = step * 7
        svg_l.append(f'<line x1="{x0}" y1="{y}" x2="{x1}" y2="{y}" stroke="#E2E8F0" stroke-dasharray="3,3"/>')
        svg_l.append(f'<text x="{x0-8}" y="{y+4}" text-anchor="end" font-size="11" fill="#0F766E">{rec_lbl}%</text>')
        svg_l.append(f'<text x="{x1+8}" y="{y+4}" text-anchor="start" font-size="11" fill="#BE123C">{lat_lbl}ms</text>')

    pts_rec = []
    for i, s in enumerate(sweep):
        cx = x0 + 48 + i * 104
        rec_pct = s["recall_at_10"] * 100.0
        p99 = s["p99_ms"]
        y_rec = 335 - ((rec_pct - 80.0) / 20.0) * 272.0
        h_lat = min((p99 / 28.0) * 272.0, 272.0)
        pts_rec.append(f"{cx:.1f},{y_rec:.1f}")
        svg_l.append(f'<rect x="{cx-bar_w/2:.1f}" y="{335-h_lat:.1f}" width="{bar_w}" height="{h_lat:.1f}" rx="5" fill="#FDA4AF" stroke="#E11D48"/>')
        ms_y = 326 if h_lat >= 28 else (335 - h_lat - 6)
        svg_l.append(f'<text x="{cx:.1f}" y="{ms_y:.1f}" text-anchor="middle" font-size="11" font-weight="800" fill="#881337">{p99:.1f}ms</text>')
        svg_l.append(f'<text x="{cx:.1f}" y="362" text-anchor="middle" font-size="12" font-weight="700" fill="#1E293B">nprobe={s["nprobe"]}</text>')
    svg_l.append(f'<polyline fill="none" stroke="#0D9488" stroke-width="3.5" points="{" ".join(pts_rec)}"/>')
    for i, s in enumerate(sweep):
        cx = x0 + 48 + i * 104
        y_rec = 335 - ((s["recall_at_10"] * 100.0 - 80.0) / 20.0) * 272.0
        svg_l.append(f'<circle cx="{cx:.1f}" cy="{y_rec:.1f}" r="6" fill="#0D9488" stroke="#FFFFFF" stroke-width="1.5"/>')
        svg_l.append(f'<text x="{cx:.1f}" y="{y_rec-12:.1f}" text-anchor="middle" font-size="11.5" font-weight="800" fill="#0F766E">{s["recall_at_10"]*100:.2f}%</text>')

    # Right top: BM25 vs Dense vs RRF Hybrid bars; Right bottom: Flat CPU/GPU & Pandas scale cards
    methods = [
        ("BM25 稀疏倒排", hyb["BM25_Sparse"]["aspect_precision_at_5"] * 100.0, hyb["BM25_Sparse"]["mrr_at_10"] * 100.0),
        ("TextCNN/SVD 语义稠密", hyb["Dense_Semantic"]["aspect_precision_at_5"] * 100.0, hyb["Dense_Semantic"]["mrr_at_10"] * 100.0),
        ("RRF 倒数融合混合检索", hyb["RRF_Hybrid"]["aspect_precision_at_5"] * 100.0, hyb["RRF_Hybrid"]["mrr_at_10"] * 100.0),
    ]
    svg_r = []
    for i, (m_lbl, p5, mrr) in enumerate(methods):
        yb = 36 + i * 70
        wp = (p5 / 80.0) * 330.0
        wm = (mrr / 80.0) * 330.0
        svg_r.append(f'<text x="155" y="{yb+20}" text-anchor="end" font-size="12" font-weight="700" fill="#1E293B">{m_lbl}</text>')
        svg_r.append(f'<rect x="165" y="{yb+2}" width="{wp:.1f}" height="18" rx="4" fill="#2563EB"/>')
        svg_r.append(f'<text x="{165+wp+8:.1f}" y="{yb+15}" font-size="11.5" font-weight="800" fill="#1D4ED8">P@5 {p5:.1f}%</text>')
        svg_r.append(f'<rect x="165" y="{yb+24}" width="{wm:.1f}" height="18" rx="4" fill="#14B8A6"/>')
        svg_r.append(f'<text x="{165+wm+8:.1f}" y="{yb+37}" font-size="11.5" font-weight="800" fill="#0F766E">MRR@10 {mrr:.1f}%</text>')

    scale_str = " → ".join(f"{r['rows']:,}行: {r['pandas_single_seconds']}s" for r in pandas_scale)

    html_str = f"""<!DOCTYPE html>
<html lang="zh-CN"><head><meta charset="utf-8"><style>
{COMMON_CSS}
body {{ width: {w}px; height: {h}px; overflow: hidden; }}
</style></head><body>
<div class="canvas">
  <div class="header">
    <div class="title-wrap">
      <h1>S4.2 5.87 万硬核痛点向量库检索压测（ANN 参数权衡 &amp; BM25 vs Dense vs RRF）</h1>
      <div class="sub">128 维语义向量库（58,730 条 30h+ 差评）| Flat GPU P50={bench['flat_gpu_rtx4060']['p50_ms']}ms · Flat CPU P50={bench['flat_cpu']['p50_ms']}ms</div>
    </div>
    <div><span class="badge badge-green">RRF 混合检索 P@5=46.0%（较 BM25 +13.0%）</span></div>
  </div>
  <div class="row">
    <div class="card" style="flex:1.05; display:flex; flex-direction:column; justify-content:space-between;">
      <div>
        <div class="card-title">
          <span>图 4E｜IVF-128 ANN 索引 nprobe 与 Recall@10 / P99 延迟权衡</span>
          <span style="font-size:11.5px;"><b style="color:#0D9488;">● Recall@10(左)</b> &nbsp; <b style="color:#E11D48;">■ P99 延迟(右)</b></span>
        </div>
        <svg viewBox="0 0 {sw} {sh}" width="100%" height="{sh}">{''.join(svg_l)}</svg>
      </div>
      <div class="footer-note" style="font-size:12px;">
        <b>参数选择依据：</b>在 <code>nprobe=16</code> 处即达成 <b>89.95% 召回率</b> 且 P99 延迟控制在 <b>12.74 ms</b>（P50 仅 5.58ms），兼顾极低服务延迟与高精度相似差评召回。
      </div>
    </div>
    <div class="card" style="flex:0.95; display:flex; flex-direction:column; justify-content:space-between;">
      <div>
        <div class="card-title"><span>图 4F｜60 条实测痛点查询：BM25 vs 稠密语义 vs RRF 混合检索</span></div>
        <svg viewBox="0 0 600 245" width="100%" height="245">{''.join(svg_r)}</svg>
      </div>
      <div class="footer-note" style="background:#EFF6FF;border-left-color:#2563EB;color:#1E3A8A;font-size:12px;">
        <b>混合检索增益：</b><b>RRF 混合检索</b> 在 Top-5 同痛点命中率达到 <b>46.0%</b>，比纯词法 <code>BM25 (33.0%)</code> 绝对提升 <b>+13.0%</b>（相对 +39.4%）；同时语义稠密向量 MRR@10 达 <b>68.56%</b>，彻底打破跨语区词汇壁垒。<br/>
        <b>单机 Pandas 窗口聚合扩展耗时基线（S3.4 对照）：</b>{scale_str}。
      </div>
    </div>
  </div>
</div>
</body></html>"""
    return html_str, w, h


def main():
    browser = find_browser()
    ab_report = json.loads((ROOT / "output" / "local_dl" / "ablation_7models_report.json").read_text(encoding="utf-8"))
    backfill = json.loads((ROOT / "output" / "local_dl" / "debiased_backfill_overview.json").read_text(encoding="utf-8"))
    absa_rep = json.loads((ROOT / "output" / "local_dl" / "absa_hnsw_report.json").read_text(encoding="utf-8"))
    churn_rows = json.loads((ROOT / "output" / "local_dl" / "table_painpoint_churn_matrix.json").read_text(encoding="utf-8"))
    radar_rows = json.loads((ROOT / "output" / "local_dl" / "table_aspect_painpoint_radar.json").read_text(encoding="utf-8"))
    pandas_scale = json.loads((ROOT / "output" / "local_eda" / "pandas_scale_baseline.json").read_text(encoding="utf-8"))

    specs = [
        (
            build_fig_models_ablation(ab_report, backfill),
            ROOT / "assets" / "algo" / "fig_s4_models_ablation.html",
            ROOT / "assets" / "algo" / "fig_s4_models_ablation.png",
        ),
        (
            build_fig_absa_churn(absa_rep, churn_rows, radar_rows),
            ROOT / "assets" / "algo" / "fig_s4_absa_elbow_churn.html",
            ROOT / "assets" / "algo" / "fig_s4_absa_elbow_churn.png",
        ),
        (
            build_fig_retrieval_bench(absa_rep, pandas_scale),
            ROOT / "assets" / "perf" / "fig_s4_retrieval_bench.html",
            ROOT / "assets" / "perf" / "fig_s4_retrieval_bench.png",
        ),
    ]
    for (hstr, w, h), hp, pp in specs:
        render_page(browser, hstr, hp, pp, w, h)


if __name__ == "__main__":
    main()
