# -*- coding: utf-8 -*-
"""生成报告用实测数据图：回归脚本构成 + 操作效率对比。"""
import os

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402

plt.rcParams["font.family"] = "Microsoft YaHei"
plt.rcParams["axes.unicode_minus"] = False

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "figs", "charts")
os.makedirs(OUT, exist_ok=True)

BLUE, GREEN, AMBER, ROSE, SLATE, CYAN = "#2563EB", "#059669", "#D97706", "#E11D48", "#64748B", "#0891B2"

# ---- 图1：回归脚本构成（按引入批次，共 38 个） ----
cats = ["基线功能回归\n(smoke…w/x)", "操作效率批次\n(y1–y6)", "审计·批量·导出\n(z1–z6)", "业务中心与双存储\n(t1–t7)"]
vals = [19, 6, 6, 7]
colors = [BLUE, GREEN, AMBER, ROSE]
fig, ax = plt.subplots(figsize=(7.6, 3.0), dpi=200)
bars = ax.barh(cats[::-1], vals[::-1], color=colors[::-1], height=0.58, zorder=3)
for b, v in zip(bars, vals[::-1]):
    ax.text(b.get_width() + 0.25, b.get_y() + b.get_height() / 2, f"{v} 个",
            va="center", fontsize=11, color="#1E293B", fontweight="bold")
ax.set_xlim(0, 22)
ax.set_xlabel("脚本数（合计 38 个，全部 PASS）", fontsize=10, color="#475569")
ax.spines[["top", "right"]].set_visible(False)
ax.spines[["left", "bottom"]].set_color("#94A3B8")
ax.tick_params(colors="#334155", labelsize=10)
ax.grid(axis="x", color="#E2E8F0", lw=0.8, zorder=0)
fig.tight_layout()
fig.savefig(os.path.join(OUT, "chart_reg_scripts.png"), facecolor="white")
plt.close(fig)

# ---- 图2：表单/工作台改版前后的实测输入次数 ----
fig, ax = plt.subplots(figsize=(7.0, 3.2), dpi=200)
labels = ["同一用户连续 3 项操作", "新增用户（含 1 次邮箱错误）"]
before, after = [16, 14], [10, 8]
x = [0, 1]
w = 0.32
b1 = ax.bar([i - w / 2 for i in x], before, w, label="改版前（多级菜单+逐项询问）", color="#94A3B8", zorder=3)
b2 = ax.bar([i + w / 2 for i in x], after, w, label="改版后（工作台+表单+回填）", color=BLUE, zorder=3)
for bs in (b1, b2):
    for b in bs:
        ax.text(b.get_x() + b.get_width() / 2, b.get_height() + 0.25, f"{b.get_height():.0f}",
                ha="center", fontsize=11, color="#1E293B", fontweight="bold")
for xi, (bf, af) in enumerate(zip(before, after)):
    ax.annotate(f"-{100 * (bf - af) / bf:.0f}%", xy=(xi + w / 2, af + 2.6), ha="center",
                fontsize=11, color=GREEN, fontweight="bold")
ax.set_xticks(x)
ax.set_xticklabels(labels, fontsize=10.5)
ax.set_ylabel("完成操作所需的输入次数", fontsize=10, color="#475569")
ax.set_ylim(0, 19)
ax.legend(frameon=False, fontsize=9.5, loc="upper right")
ax.spines[["top", "right"]].set_visible(False)
ax.spines[["left", "bottom"]].set_color("#94A3B8")
ax.tick_params(colors="#334155", labelsize=10)
ax.grid(axis="y", color="#E2E8F0", lw=0.8, zorder=0)
fig.tight_layout()
fig.savefig(os.path.join(OUT, "chart_efficiency.png"), facecolor="white")
plt.close(fig)
print("charts ok")
