# -*- coding: utf-8 -*-
"""
《大数据架构与技术》第一次答辩 PPT（16:9 宽屏，9 页 Claude 极简线条纸张风）
严格聚焦一答三大主题：数据集采集及预处理、系统安装部署与压测、课程项目设计思路（不含二答产品界面与具体算法展示）。
输出：docs/一答PPT_final.pptx
"""

import os
from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.util import Inches, Pt


ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "assets")
DOCS = os.path.join(ROOT, "docs")
os.makedirs(DOCS, exist_ok=True)
OUT_PPTX = os.path.join(DOCS, "一答PPT_v2_极简风.pptx")

# Claude (Anthropic) 官网极简纸张风色板：暖象牙白 + 1px 细线 + 深炭黑 + 克制陶土橙
C_PAPER = RGBColor(250, 249, 245)        # #FAF9F5 主背景
C_SURFACE = RGBColor(255, 255, 255)      # #FFFFFF 卡片底
C_STONE = RGBColor(242, 240, 233)        # #F2F0E9 浅暖灰底
C_BORDER = RGBColor(222, 219, 210)       # #DEDBD2 1px 极细线条
C_INK = RGBColor(26, 25, 23)             # #1A1917 主炭黑文字
C_MUTED = RGBColor(107, 104, 96)         # #6B6860 辅助暖灰
C_TERRA = RGBColor(217, 119, 87)         # #D97757 Claude 陶土赤陶橙
C_TERRA_SOFT = RGBColor(251, 240, 236)   # #FBF0EC 极浅陶土底
C_SAGE = RGBColor(46, 117, 88)           # #2E7558 克制鼠尾草绿（仅用于状态标注）
C_DARK_TERM = RGBColor(28, 28, 30)       # 终端截图底衬

FONT_ZH = "Microsoft YaHei"


def set_bg(slide, color=C_PAPER):
    bg = slide.background
    fill = bg.fill
    fill.solid()
    fill.fore_color.rgb = color


def add_line(slide, x, y, w, h=0.012, color=C_BORDER):
    sh = slide.shapes.add_shape(MSO_SHAPE.RECTANGLE, Inches(x), Inches(y), Inches(w), Inches(h))
    sh.shadow.inherit = False
    sh.fill.solid()
    sh.fill.fore_color.rgb = color
    sh.line.fill.background()
    return sh


def add_box(slide, x, y, w, h, fill_color=C_SURFACE, border_color=C_BORDER, border_pt=0.85, rounded=False, radius=0.04):
    shape_type = MSO_SHAPE.ROUNDED_RECTANGLE if rounded else MSO_SHAPE.RECTANGLE
    sh = slide.shapes.add_shape(shape_type, Inches(x), Inches(y), Inches(w), Inches(h))
    if rounded:
        sh.adjustments[0] = radius
    sh.shadow.inherit = False
    sh.fill.solid()
    sh.fill.fore_color.rgb = fill_color
    if border_color is not None:
        sh.line.color.rgb = border_color
        sh.line.width = Pt(border_pt)
    else:
        sh.line.fill.background()
    return sh


def add_tag(slide, x, y, w, h, text, fill_color=C_STONE, text_color=C_INK, border_color=C_BORDER, font_size=9.5, bold=True):
    sh = add_box(slide, x, y, w, h, fill_color=fill_color, border_color=border_color, border_pt=0.75, rounded=True, radius=0.35)
    tf = sh.text_frame
    tf.word_wrap = False
    tf.vertical_anchor = MSO_ANCHOR.MIDDLE
    tf.margin_left = Inches(0.08)
    tf.margin_right = Inches(0.08)
    tf.margin_top = Inches(0.01)
    tf.margin_bottom = Inches(0.01)
    p = tf.paragraphs[0]
    p.alignment = PP_ALIGN.CENTER
    run = p.add_run()
    run.text = text
    run.font.name = FONT_ZH
    run.font.size = Pt(font_size)
    run.font.bold = bold
    run.font.color.rgb = text_color
    return sh


def add_text(slide, x, y, w, h, text, size=11.5, color=C_INK, bold=False,
             align=PP_ALIGN.LEFT, anchor=MSO_ANCHOR.TOP, line_spacing=1.22):
    tb = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = tb.text_frame
    tf.word_wrap = True
    tf.vertical_anchor = anchor
    tf.margin_left = Inches(0.03)
    tf.margin_right = Inches(0.03)
    tf.margin_top = Inches(0.02)
    tf.margin_bottom = Inches(0.02)
    for idx, line in enumerate(text.split("\n")):
        p = tf.paragraphs[0] if idx == 0 else tf.add_paragraph()
        p.alignment = align
        p.line_spacing = line_spacing
        run = p.add_run()
        run.text = line
        run.font.name = FONT_ZH
        run.font.size = Pt(size)
        run.font.bold = bold
        run.font.color.rgb = color
    return tb


def add_pic_fit(slide, img_path, bx, by, bw, bh):
    with Image.open(img_path) as im:
        iw, ih = im.size
    ratio = float(iw) / float(ih)
    bratio = float(bw) / float(bh)
    if ratio >= bratio:
        w = bw
        h = bw / ratio
    else:
        h = bh
        w = bh * ratio
    x = bx + (bw - w) / 2.0
    y = by + (bh - h) / 2.0
    return slide.shapes.add_picture(img_path, Inches(x), Inches(y), width=Inches(w), height=Inches(h))


def add_header_and_footer(slide, section_tag, title, subtitle, page_num, total_pages=9):
    set_bg(slide, C_PAPER)
    # 顶部极细线 + 章节序号
    add_tag(slide, 0.50, 0.28, 1.85, 0.30, section_tag, fill_color=C_TERRA_SOFT, text_color=C_TERRA, border_color=C_TERRA, font_size=9.5)
    add_text(slide, 2.48, 0.23, 10.35, 0.40, title, size=20, color=C_INK, bold=True, anchor=MSO_ANCHOR.MIDDLE)
    add_text(slide, 0.50, 0.65, 12.33, 0.28, subtitle, size=10.5, color=C_MUTED)
    add_line(slide, 0.50, 0.98, 12.33, 0.012, C_BORDER)

    # 页脚
    add_line(slide, 0.50, 7.08, 12.33, 0.012, C_BORDER)
    add_text(slide, 0.50, 7.13, 9.2, 0.26, "《大数据架构与技术》课程项目 · 第一次答辩", size=9.2, color=C_MUTED, anchor=MSO_ANCHOR.MIDDLE)
    add_text(slide, 10.5, 7.13, 2.33, 0.26, "{:02d} / {:02d}".format(page_num, total_pages), size=9.2, color=C_MUTED, bold=True, align=PP_ALIGN.RIGHT, anchor=MSO_ANCHOR.MIDDLE)


def add_minimal_table(slide, x, y, w, h, headers, rows, col_widths):
    shape = slide.shapes.add_table(len(rows) + 1, len(headers), Inches(x), Inches(y), Inches(w), Inches(h))
    tbl = shape.table
    for i, cw in enumerate(col_widths):
        tbl.columns[i].width = Inches(cw)

    for c_idx, h_text in enumerate(headers):
        cell = tbl.cell(0, c_idx)
        cell.fill.solid()
        cell.fill.fore_color.rgb = C_STONE
        cell.vertical_anchor = MSO_ANCHOR.MIDDLE
        cell.margin_left = Inches(0.08)
        cell.margin_right = Inches(0.08)
        p = cell.text_frame.paragraphs[0]
        p.alignment = PP_ALIGN.LEFT
        r = p.add_run()
        r.text = h_text
        r.font.name = FONT_ZH
        r.font.size = Pt(9.8)
        r.font.bold = True
        r.font.color.rgb = C_INK

    for r_idx, row in enumerate(rows, 1):
        for c_idx, val in enumerate(row):
            cell = tbl.cell(r_idx, c_idx)
            cell.fill.solid()
            cell.fill.fore_color.rgb = C_SURFACE if r_idx % 2 == 1 else C_PAPER
            cell.vertical_anchor = MSO_ANCHOR.MIDDLE
            cell.margin_left = Inches(0.08)
            cell.margin_right = Inches(0.08)
            p = cell.text_frame.paragraphs[0]
            p.alignment = PP_ALIGN.LEFT
            r = p.add_run()
            r.text = val
            r.font.name = FONT_ZH
            r.font.size = Pt(9.5)
            r.font.bold = (c_idx == 0)
            r.font.color.rgb = C_INK if c_idx == 0 else C_MUTED
    return shape


# ---------------------------------------------------------------------------
# Slide 1: 封面（Claude 极简线条纸张风）
# ---------------------------------------------------------------------------
def build_slide1_cover(prs):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    set_bg(slide, C_PAPER)

    # 极简装饰：顶部细线 + 右侧极简几何线框装饰（无AI发光渐变）
    add_line(slide, 0.75, 0.72, 11.83, 0.015, C_BORDER)
    add_box(slide, 10.65, 1.05, 1.93, 1.93, fill_color=C_PAPER, border_color=C_BORDER, border_pt=1.0, rounded=False)
    add_box(slide, 10.90, 1.30, 1.43, 1.43, fill_color=C_STONE, border_color=C_BORDER, border_pt=0.85, rounded=False)
    add_line(slide, 11.20, 2.02, 0.83, 0.025, C_TERRA)

    add_tag(slide, 0.75, 1.05, 3.65, 0.34, "重庆大学 · 《大数据架构与技术》 · 第一次答辩",
            fill_color=C_TERRA_SOFT, text_color=C_TERRA, border_color=C_TERRA, font_size=10)

    add_text(
        slide, 0.75, 1.85, 9.5, 1.65,
        "Steam 游戏评论\n多源大数据分析平台",
        size=42, color=C_INK, bold=True, line_spacing=1.18
    )
    add_line(slide, 0.75, 3.72, 1.15, 0.045, C_TERRA)
    add_text(
        slide, 0.75, 4.02, 9.6, 0.50,
        "数据集采集与预处理方法   ·   华为云双节点部署与验证   ·   课程项目设计思路",
        size=14.5, color=C_MUTED
    )

    # 底部极简信息栏（三列线条分隔）
    add_line(slide, 0.75, 5.42, 11.83, 0.012, C_BORDER)
    cols = [
        ("汇报团队", "严浩睿、队友（2 人并行协作）"),
        ("指导教师", "冯永"),
        ("答辩阶段 / 日期", "第一次答辩  |  2026 年 11 月 30 日"),
    ]
    for i, (k, v) in enumerate(cols):
        cx = 0.75 + i * 4.0
        add_text(slide, cx, 5.65, 3.6, 0.28, k, size=9.8, color=C_MUTED, bold=True)
        add_text(slide, cx, 5.95, 3.8, 0.38, v, size=12.5, color=C_INK, bold=False)

    add_line(slide, 0.75, 6.72, 11.83, 0.012, C_BORDER)
    add_text(
        slide, 0.75, 6.82, 11.83, 0.30,
        "注：本次一答聚焦数据湖仓底座、双节点部署实测与总体设计框架；产品前端页面与具体算法模型效果将于第二次答辩重点汇报。",
        size=9.5, color=C_MUTED
    )


# ---------------------------------------------------------------------------
# Slide 2: 目录（对齐参考 PPT 结构：简洁 3 大模块）
# ---------------------------------------------------------------------------
def build_slide2_toc(prs):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    set_bg(slide, C_PAPER)
    add_line(slide, 0.75, 0.72, 11.83, 0.015, C_BORDER)

    add_text(slide, 0.75, 1.05, 4.0, 0.55, "目录  CONTENTS", size=24, color=C_INK, bold=True)
    add_line(slide, 0.75, 1.65, 0.75, 0.04, C_TERRA)
    add_text(slide, 0.75, 1.85, 3.8, 1.2,
             "围绕第一次答辩核心要求，依次汇报数据准备、双节点集群部署以及项目总体设计思路。",
             size=11.5, color=C_MUTED, line_spacing=1.4)

    items = [
        ("01", "数据集采集及预处理方法", "五语区多源接口采集、UTF-8 JSONL 格式规范、HDFS 入湖、PySpark 清洗质控与盲标校准"),
        ("02", "系统安装部署与效能验证", "华为云跨账号双节点架构、Hadoop/Spark/MySQL 8.0 部署验收截图、Parquet 压缩与 Local vs 集群耗时对比"),
        ("03", "课程项目总体设计思路", "真实业务痛点破题、三层分布式总体技术框架、双人并行分工与二阶段规划"),
    ]
    for idx, (num, title, desc) in enumerate(items):
        iy = 1.45 + idx * 1.72
        add_box(slide, 5.05, iy, 7.53, 1.42, fill_color=C_SURFACE, border_color=C_BORDER, border_pt=0.9, rounded=True, radius=0.04)
        add_text(slide, 5.32, iy + 0.22, 0.85, 0.55, num, size=26, color=C_TERRA, bold=True)
        add_line(slide, 6.22, iy + 0.26, 0.015, 0.88, C_BORDER)
        add_text(slide, 6.45, iy + 0.22, 5.85, 0.38, title, size=16, color=C_INK, bold=True)
        add_text(slide, 6.45, iy + 0.66, 5.85, 0.60, desc, size=10.5, color=C_MUTED, line_spacing=1.32)

    add_line(slide, 0.75, 7.08, 11.83, 0.012, C_BORDER)
    add_text(slide, 10.5, 7.13, 2.08, 0.26, "02 / 09", size=9.2, color=C_MUTED, bold=True, align=PP_ALIGN.RIGHT)


# ---------------------------------------------------------------------------
# Slide 3: 1. 数据集采集 — 来源、配比与格式规范
# ---------------------------------------------------------------------------
def build_slide3_collect(prs):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_and_footer(
        slide, "01 · 数据采集", "数据集来源、多语区采集策略与存储格式",
        "基于 Steam 官方免登录公开接口双机异步采集，精选 30 款代表作覆盖 5 大语区", 3
    )

    # 左侧：采集来源与工程规范卡片
    add_box(slide, 0.50, 1.18, 6.05, 5.65, fill_color=C_SURFACE, border_color=C_BORDER, rounded=True, radius=0.03)
    add_text(slide, 0.72, 1.34, 5.6, 0.34, "一、多源采集接口与工程规范", size=13.5, color=C_INK, bold=True)
    add_line(slide, 0.72, 1.72, 5.60, 0.012, C_BORDER)

    sources = [
        ("1. 评论主表 (ods_reviews)", "GetAppReviews/v1 按 cursor 分页抓取，原生捕获 language、playtime_at_review、last_played、refunded 等字段"),
        ("2. 游戏静态维表 (dim_games)", "appdetails 接口串行限流采集，获取价格、折扣、品类 Tags 与 Metacritic 媒体评分（30 款）"),
        ("3. 官方补丁流 (dim_patches)", "ISteamNews 接口拉取历次版本更新公告时间戳（2,477 条），用于评论与版本节点关联"),
        ("4. 在线人数快照 (dim_ccu)", "GetNumberOfCurrentPlayers 获取 30 款游戏并发在线人数基线"),
        ("工程硬规范：全程 UTF-8 JSONL", "评论含大量换行、引号、日韩假名与 Emoji，禁止转 CSV 防 Spark 列错位；双机分片零重叠采集 + SHA-256 脱敏"),
    ]
    for i, (st, sd) in enumerate(sources):
        sy = 1.88 + i * 0.96
        add_box(slide, 0.72, sy, 0.08, 0.72, fill_color=C_TERRA if i == 4 else C_INK, border_color=None)
        add_text(slide, 0.92, sy - 0.02, 5.40, 0.28, st, size=10.8, color=C_INK, bold=True)
        add_text(slide, 0.92, sy + 0.26, 5.40, 0.55, sd, size=9.6, color=C_MUTED, line_spacing=1.22)

    # 右侧：实采规模表 + 五语区配比说明
    add_box(slide, 6.75, 1.18, 6.08, 5.65, fill_color=C_SURFACE, border_color=C_BORDER, rounded=True, radius=0.03)
    add_text(slide, 6.97, 1.34, 5.6, 0.34, "二、全量实采规模与五语区定向配比", size=13.5, color=C_INK, bold=True)
    add_line(slide, 6.97, 1.72, 5.64, 0.012, C_BORDER)

    add_minimal_table(
        slide, 6.97, 1.88, 5.64, 2.35,
        ["语区 (language)", "实采条数", "占比", "采集定位说明"],
        [
            ["schinese (简中)", "249,333 条", "67.19%", "主分析语区（防英文挤占）"],
            ["english (英文)", "85,662 条", "23.08%", "跨语区好评率对比基线"],
            ["japanese (日文)", "24,875 条", "6.70%", "东亚区严格评价对照"],
            ["koreana (韩文)", "5,624 条", "1.52%", "补充东亚多语种样本"],
            ["tchinese (繁中)", "5,603 条", "1.51%", "中文变体与地区差异"],
            ["全量合计 (30 款)", "371,097 条", "100.0%", "384.20 MB JSONL（0 重复）"],
        ],
        [1.55, 1.15, 0.78, 2.16]
    )

    add_box(slide, 6.97, 4.46, 5.64, 2.15, fill_color=C_STONE, border_color=C_BORDER, rounded=True, radius=0.04)
    add_text(slide, 7.15, 4.58, 5.28, 0.28, "为什么精选 30 款游戏并定向配比五语区？", size=10.8, color=C_INK, bold=True)
    add_text(
        slide, 7.15, 4.92, 5.28, 1.55,
        "• 选品覆盖五大类：口碑逆袭作（2077/无人深空）、优化/锁区争议作（怪猎荒野/绝地潜兵2）、长线网游（CS2/Dota2）、国产热点（黑神话）与高分买断基线（法环/星露谷）。\n"
        "• 避免 language=all 导致英文占比过高挤占中文研究样本；同时保留 12 万+ 英/日/韩对照样本，支撑跨语区好评率偏差分析。",
        size=9.8, color=C_MUTED, line_spacing=1.32
    )


# ---------------------------------------------------------------------------
# Slide 4: 1. 数据集采集 — 上传 HDFS 实测截图（对齐参考 PPT 第 5 页）
# ---------------------------------------------------------------------------
def build_slide4_hdfs_ingest(prs):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_and_footer(
        slide, "01 · 数据入湖", "全量数据校验与上传 HDFS 分布式文件系统",
        "先压缩传输（68.6 MB）至云端 Master，解压为 384.2 MB 未压缩 JSONL 后推送 HDFS 保障并行切分", 4
    )

    # 左图：解压与 wc -l 行数统计
    add_box(slide, 0.50, 1.18, 6.05, 4.75, fill_color=C_SURFACE, border_color=C_BORDER, rounded=True, radius=0.03)
    add_text(slide, 0.70, 1.32, 5.65, 0.30, "步骤 1：云端解压与全量行数核验（371,097 条评论 + 维表）", size=11, color=C_INK, bold=True)
    add_box(slide, 0.70, 1.70, 5.65, 4.02, fill_color=C_DARK_TERM, border_color=C_BORDER)
    add_pic_fit(slide, os.path.join(ASSETS, "data_samples", "05_全量数据解压与wc行数统计_371097条.png"), 0.76, 1.76, 5.53, 3.90)

    # 右图：hdfs dfs -put 与目录核验
    add_box(slide, 6.75, 1.18, 6.08, 4.75, fill_color=C_SURFACE, border_color=C_BORDER, rounded=True, radius=0.03)
    add_text(slide, 6.95, 1.32, 5.68, 0.30, "步骤 2：推送 HDFS ODS 目录与容量核验（/steam/ods/*）", size=11, color=C_INK, bold=True)
    add_box(slide, 6.95, 1.70, 5.68, 4.02, fill_color=C_DARK_TERM, border_color=C_BORDER)
    add_pic_fit(slide, os.path.join(ASSETS, "data_samples", "03_HDFS入湖上传与目录核验_ods.png"), 7.01, 1.76, 5.56, 3.90)

    # 底部极简说明栏
    add_box(slide, 0.50, 6.10, 12.33, 0.80, fill_color=C_STONE, border_color=C_BORDER, rounded=True, radius=0.04)
    add_text(
        slide, 0.72, 6.18, 11.90, 0.64,
        "HDFS 目录分层规划：/steam/ods/reviews（384.2 M 原始评论） · /steam/ods/games（21.1 K） · /steam/ods/patches（1.9 M） · /steam/ods/ccu（3.0 K）\n"
        "关键细节：不直接把 .gz 丢进 Spark 读取，因为 gzip 不支持跨块切分（仅 1 个 Task 易使 1g Worker OOM）；解压后按 HDFS 块并行读取。",
        size=10.0, color=C_INK, line_spacing=1.32
    )


# ---------------------------------------------------------------------------
# Slide 5: 2. 系统安装部署 — 华为云双节点配置与启动日志
# ---------------------------------------------------------------------------
def build_slide5_deploy_nodes(prs):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_and_footer(
        slide, "02 · 系统部署", "华为云双节点分布式环境安装与进程启动验收",
        "CentOS 8.2 · OpenJDK 1.8.0_312 · Hadoop 2.8.5 · Spark 2.4.4 · Python 3.6.8 (jieba/numpy/PyMySQL) · MySQL 8.0", 5
    )

    # 顶部双节点配置简表
    add_minimal_table(
        slide, 0.50, 1.14, 12.33, 1.08,
        ["节点角色", "公网 / 内网 IP", "硬件规格", "部署组件与守护进程", "关键安全与环境调优"],
        [
            ["Master 主节点", "121.36.41.238 / 192.168.0.185", "8 GB RAM · 60 GB 磁盘", "NameNode, SecondaryNN, RM, Spark Master, MySQL 8.0", "白名单安全组；MySQL 限 256M 内存仅监听本机"],
            ["Slave01 从节点", "120.46.86.255 / 192.168.0.19", "4 GB RAM · 40 GB 磁盘", "DataNode, NodeManager, Spark Worker (1C / 1g)", "双节点 Python 3.6.8 + jieba 0.42.1 对齐；全协议互通"],
        ],
        [1.45, 2.45, 1.80, 3.38, 3.25]
    )

    # 2x2 真实部署启动截图
    grid = [
        (0.50, 2.38, 6.06, 2.22, "图 2A | HDFS 启动日志（start-dfs.sh）", os.path.join(ASSETS, "cluster", "02_HDFS启动日志_start-dfs.png"), True),
        (6.77, 2.38, 6.06, 2.22, "图 2B | Spark 集群启动（start-master / start-slaves）", os.path.join(ASSETS, "cluster", "04_Spark启动日志_start-master与slaves.png"), True),
        (0.50, 4.72, 6.06, 2.22, "图 2C | 双节点 JPS 7 大守护进程同屏验收（4 + 3）", os.path.join(ASSETS, "cluster", "01_双节点JPS进程验收_master与slave01.png"), True),
        (6.77, 4.72, 6.06, 2.22, "图 2D | MySQL 8.0 安装调优（256M 缓存与运行状态）", os.path.join(ASSETS, "cluster", "10_MySQL8.0内存调优_256M与启动状态.png"), True),
    ]
    for gx, gy, gw, gh, title, img_p, dark_bg in grid:
        add_box(slide, gx, gy, gw, gh, fill_color=C_SURFACE, border_color=C_BORDER, rounded=True, radius=0.03)
        add_text(slide, gx + 0.14, gy + 0.06, gw - 0.28, 0.26, title, size=10.0, color=C_INK, bold=True)
        add_box(slide, gx + 0.14, gy + 0.35, gw - 0.28, gh - 0.44, fill_color=C_DARK_TERM if dark_bg else C_PAPER, border_color=C_BORDER, border_pt=0.5)
        add_pic_fit(slide, img_p, gx + 0.18, gy + 0.39, gw - 0.36, gh - 0.52)


# ---------------------------------------------------------------------------
# Slide 6: 2. 系统安装部署 — WebUI 监控与跨账号网络排障
# ---------------------------------------------------------------------------
def build_slide6_webui_verify(prs):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_and_footer(
        slide, "02 · 部署验收", "WebUI 在线监控状态与跨账号云网避坑实录",
        "HDFS (:50070)、Spark Master (:8080)、YARN (:8088) 三大 Web 控制台状态全绿，并完成分布式冒烟测试", 6
    )

    # 裁去 HDFS Overview 左右大白边
    hdfs_orig = os.path.join(ASSETS, "cluster", "05_WebUI_HDFS_Overview概览.png")
    hdfs_crop = os.path.join(DOCS, "_tmp_hdfs_crop.png")
    with Image.open(hdfs_orig) as im:
        iw, ih = im.size
        im.crop((int(iw * 0.13), 0, int(iw * 0.87), ih)).save(hdfs_crop)

    # 左上 HDFS，左下 YARN，右上 Spark，右下排障总结
    panels = [
        (0.50, 1.18, 6.06, 2.80, "图 2E | HDFS WebUI (:50070) — Active · SafeMode OFF · 39.12 GB", hdfs_crop),
        (6.77, 1.18, 6.06, 2.80, "图 2F | Spark Master WebUI (:8080) — Alive Workers=1 · 冒烟任务 FINISHED", os.path.join(ASSETS, "cluster", "07_WebUI_Spark_Master与冒烟任务.png")),
        (0.50, 4.12, 6.06, 2.80, "图 2G | YARN WebUI (:8088) — Active Nodes=1 (slave01 RUNNING)", os.path.join(ASSETS, "cluster", "08_WebUI_YARN_节点状态.png")),
    ]
    for px, py, pw, ph, title, img_p in panels:
        add_box(slide, px, py, pw, ph, fill_color=C_SURFACE, border_color=C_BORDER, rounded=True, radius=0.03)
        add_text(slide, px + 0.14, py + 0.08, pw - 0.28, 0.26, title, size=10.0, color=C_INK, bold=True)
        add_pic_fit(slide, img_p, px + 0.14, py + 0.38, pw - 0.28, ph - 0.48)

    if os.path.exists(hdfs_crop):
        os.remove(hdfs_crop)

    # 右下：3 条真实运维避坑总结
    add_box(slide, 6.77, 4.12, 6.06, 2.80, fill_color=C_STONE, border_color=C_BORDER, rounded=True, radius=0.03)
    add_text(slide, 6.97, 4.24, 5.66, 0.30, "跨账号双节点部署关键避坑记录（实测解决）", size=11.5, color=C_INK, bold=True)
    add_line(slide, 6.97, 4.58, 5.66, 0.012, C_BORDER)
    fixes = [
        "1. 跨账号私网隔离打通：两台云主机分属不同账号，VPC 内网不互通；/etc/hosts 采用“本机写内网 IP、对端写公网 IP”，HDFS 开启 use.datanode.hostname。",
        "2. 根治 Shuffle NoRouteToHost：将 spark-env.sh 中 SPARK_LOCAL_IP 改为 SPARK_LOCAL_HOSTNAME，使 Executor 按公网解析主机名通信。",
        "3. 安全组加固与依赖对齐：收紧公网访问仅保留教学与节点白名单；双节点统一安装 Python 3.6.8 + jieba 0.42.1 + PyMySQL 1.0.2。",
    ]
    for i, ftxt in enumerate(fixes):
        add_text(slide, 6.97, 4.70 + i * 0.72, 5.66, 0.68, ftxt, size=9.6, color=C_MUTED, line_spacing=1.24)


# ---------------------------------------------------------------------------
# Slide 7: 3. 数据预处理方法 — PySpark 六维清洗、盲标与 Parquet 存储优化
# ---------------------------------------------------------------------------
def build_slide7_preprocess(prs):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_and_footer(
        slide, "03 · 数据预处理", "PySpark 分布式六维清洗质控、盲标校准与 Parquet 存储优化",
        "全量 371,097 条评论在双节点上端到端清洗仅耗时 115.33s，保留有效记录 367,646 条（99.07%）", 7
    )

    # 左侧：六维质控清洗实测表
    add_box(slide, 0.50, 1.18, 7.65, 5.72, fill_color=C_SURFACE, border_color=C_BORDER, rounded=True, radius=0.03)
    add_text(slide, 0.70, 1.32, 7.25, 0.30, "一、PySpark 六维自动化数据质控结果（spark_clean_qc.py）", size=12.0, color=C_INK, bold=True)
    add_minimal_table(
        slide, 0.70, 1.72, 7.25, 4.05,
        ["质控维度", "全量实测结果", "清洗治理策略"],
        [
            ["1. 完整性", "主键/语区 100%，正文非空 99.76%", "显式 cast 修复字符串评分；缺失时长回落总时长"],
            ["2. 唯一性", "去重前/后均为 371,097（0 重复）", "按 recommendationid 全局去重，验证分片零重叠"],
            ["3. 一致性", "时长倒挂 7 条，时间戳倒挂 0 条", "greatest() 修正时长顺序；7 天窗口安全判定弃坑"],
            ["4. 有效性", "剔除空/非法 3,451 条（保留 99.07%）", "盲文点阵/复读先打标（4,655 条）再清理；极长高时长不误删"],
            ["5. 准确性", "100 条双人 4 分类盲标 κ = 0.8116", "4 分类一致率 86%，86 条金标验证规则准确率 93.02%"],
            ["6. 时效覆盖", "2014~2026 年，维表 Join 匹配 100%", "广播 2,477 条补丁 bisect_right 计算距最近补丁天数"],
        ],
        [1.15, 2.65, 3.45]
    )
    add_text(
        slide, 0.70, 5.92, 7.25, 0.82,
        "• 跨语区长度尺度对齐：实测日文 P50 长度为英文的 6.25 倍，清洗阶段按语区构造规范化长度 review_unit_len（中日韩按字符、英文按词数），避免一刀切误杀有效短评。",
        size=9.6, color=C_MUTED, line_spacing=1.28
    )

    # 右侧：ODS vs DWD Parquet 实测对比 + 洞察
    add_box(slide, 8.35, 1.18, 4.48, 5.72, fill_color=C_SURFACE, border_color=C_BORDER, rounded=True, radius=0.03)
    add_text(slide, 8.55, 1.32, 4.08, 0.30, "二、ODS vs DWD 存储格式实测对比", size=12.0, color=C_INK, bold=True)

    add_minimal_table(
        slide, 8.55, 1.72, 4.08, 2.25,
        ["存储格式", "HDFS 体积", "查询耗时"],
        [
            ["Raw JSONL (ODS)", "384.20 MB", "10.265 s"],
            ["无分区 Parquet", "130.11 MB (-66.1%)", "2.211 s (4.64×)"],
            ["分区 Parquet (DWD)", "133.85 MB (-65.2%)", "2.034 s (5.05×)"],
        ],
        [1.52, 1.40, 1.16]
    )

    add_box(slide, 8.55, 4.18, 4.08, 2.50, fill_color=C_STONE, border_color=C_BORDER, rounded=True, radius=0.04)
    add_text(slide, 8.72, 4.30, 3.74, 0.28, "分区策略与存储优化结论", size=10.5, color=C_INK, bold=True)
    add_text(
        slide, 8.72, 4.62, 3.74, 1.95,
        "1. 列裁剪 + Snappy 压缩：DWD 省去 65.16% 存储空间，聚合查询跳过长文本正文提速 4.64×。\n"
        "2. 分区裁剪设计：按 (appid, review_year) 分区仅增加 3.74 MB 元数据，即可让单游戏查询再提速至 5.05×，同时避免按月分区的海量小文件 OOM。",
        size=9.5, color=C_MUTED, line_spacing=1.30
    )


# ---------------------------------------------------------------------------
# Slide 8: 3. 数据预处理 — Local vs Spark 集群清洗对比（对标参考 PPT 第 7–10 页）
# ---------------------------------------------------------------------------
def build_slide8_local_vs_cluster(prs):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_and_footer(
        slide, "03 · 性能验证", "全量清洗对比实验：Local 单机模式 vs 华为云双节点集群",
        "同为 1 Core 对全量 371,097 条评论执行相同六维清洗与分区落盘，验证分布式数据本地性优势", 8
    )

    # 上排左右：真实 spark-submit 提交命令截图
    add_box(slide, 0.50, 1.18, 6.05, 2.72, fill_color=C_SURFACE, border_color=C_BORDER, rounded=True, radius=0.03)
    add_text(slide, 0.70, 1.30, 5.65, 0.28, "实验 A：Spark 集群模式提交（--master spark://master:7077）", size=10.5, color=C_INK, bold=True)
    add_box(slide, 0.70, 1.64, 5.65, 2.10, fill_color=C_DARK_TERM, border_color=C_BORDER)
    add_pic_fit(slide, os.path.join(ASSETS, "perf", "03_Spark集群提交命令_全量清洗full.png"), 0.76, 1.70, 5.53, 1.98)

    add_box(slide, 6.75, 1.18, 6.08, 2.72, fill_color=C_SURFACE, border_color=C_BORDER, rounded=True, radius=0.03)
    add_text(slide, 6.95, 1.30, 5.68, 0.28, "实验 B：Local 单机对比提交（--master local[1]）", size=10.5, color=C_INK, bold=True)
    add_box(slide, 6.95, 1.64, 5.68, 2.10, fill_color=C_DARK_TERM, border_color=C_BORDER)
    add_pic_fit(slide, os.path.join(ASSETS, "perf", "04_Spark单机对比提交命令_bench_local.png"), 7.01, 1.70, 5.56, 1.98)

    # 下排左：实测对比数据表；下排右：核心原理解读
    add_box(slide, 0.50, 4.06, 7.35, 2.86, fill_color=C_SURFACE, border_color=C_BORDER, rounded=True, radius=0.03)
    add_text(slide, 0.70, 4.18, 6.95, 0.30, "全量 371,097 条端到端 ETL 实测对比（产出 100% 一致）", size=11.5, color=C_INK, bold=True)
    add_minimal_table(
        slide, 0.70, 4.56, 6.95, 2.12,
        ["运行模式", "资源配置", "全量 ETL 耗时", "加速比 / 降幅"],
        [
            ["Local 单机 (local[1])", "Driver 2g (Master)", "1406.93 秒 (23分27秒)", "1.00× (基准)"],
            ["双节点集群 (master:7077)", "Driver 2g / Exec 1g (1C)", "115.33 秒 (1分55秒)", "12.20× (-91.8%)"],
        ],
        [1.95, 1.85, 1.75, 1.40]
    )

    add_box(slide, 8.05, 4.06, 4.78, 2.86, fill_color=C_STONE, border_color=C_BORDER, rounded=True, radius=0.03)
    add_text(slide, 8.25, 4.18, 4.38, 0.30, "为什么同为 1 Core，集群快了 12.20 倍？", size=11.2, color=C_INK, bold=True)
    add_line(slide, 8.25, 4.54, 4.38, 0.012, C_BORDER)
    add_text(
        slide, 8.25, 4.68, 4.38, 2.10,
        "实证大数据核心原理 —— Data Locality（移动计算而非移动数据）：\n"
        "• HDFS 数据块存放在 slave01 上，集群模式把计算 Task 调度到 slave01 本地直接读写磁盘；\n"
        "• local[1] 强制在 master 运行，必须跨公网反复拉取 384.2 MB 原文并回写几十个分区目录，网络 I/O 成为瓶颈。",
        size=9.8, color=C_MUTED, line_spacing=1.32
    )


# ---------------------------------------------------------------------------
# Slide 9: 4. 课程项目设计思路（点到为止的总体架构 + 二阶段规划 + 致谢）
# ---------------------------------------------------------------------------
def build_slide9_design(prs):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_and_footer(
        slide, "04 · 设计思路", "课程项目总体设计思路、三层技术框架与二阶段规划",
        "针对“低时长水评干扰、高时长真爱差评被淹没、跨语区口碑剪刀差”三大痛点设计端到端分析架构", 9
    )

    # 上半部分：极简三层架构图（数据层 -> 处理层 -> 应用规划层，对标股票 PPT 第 20 页）
    layers = [
        ("01 数据采集与湖仓层", "多源公开接口（UTF-8 JSONL）\n→ HDFS ODS 原始层\n→ PySpark 六维质控清洗\n→ DWD 分区 Parquet 湖仓", "阶段 1 已完工（36.7 万净评）", C_SAGE),
        ("02 分布式分析与存储层", "Spark SQL 多维口碑统计\n（语区分化 / 时长分桶 / 补丁波峰）\n→ Spark MLlib 与深度特征分析\n→ MySQL 8.0 业务库存储", "阶段 2 持续深化（二答核心）", C_TERRA),
        ("03 业务应用与可视化层", "Flask 后端指标查询接口\n→ 交互式多维分析图表\n→ 跨语区口碑脱水对比\n→ 高时长差评痛点洞察输出", "二阶段完成开发与系统演示", C_MUTED),
    ]
    for i, (ltitle, lbody, lstatus, accent) in enumerate(layers):
        lx = 0.50 + i * 4.28
        add_box(slide, lx, 1.24, 3.78, 3.10, fill_color=C_SURFACE, border_color=C_BORDER, rounded=True, radius=0.04)
        add_line(slide, lx + 0.02, 1.24, 3.74, 0.045, accent)
        add_text(slide, lx + 0.20, 1.44, 3.38, 0.34, ltitle, size=13, color=C_INK, bold=True)
        add_line(slide, lx + 0.20, 1.84, 3.38, 0.012, C_BORDER)
        add_text(slide, lx + 0.20, 1.98, 3.38, 1.65, lbody, size=10.5, color=C_MUTED, line_spacing=1.42)
        add_tag(slide, lx + 0.20, 3.82, 3.38, 0.34, lstatus, fill_color=C_STONE, text_color=C_INK, border_color=C_BORDER, font_size=9.5)

        if i < 2:
            # 极简箭头线
            add_text(slide, lx + 3.80, 2.55, 0.46, 0.45, "→", size=22, color=C_TERRA, bold=True, align=PP_ALIGN.CENTER, anchor=MSO_ANCHOR.MIDDLE)

    # 下半部分：业务痛点与二阶段任务规划 + 致谢收尾
    add_box(slide, 0.50, 4.56, 7.65, 2.30, fill_color=C_STONE, border_color=C_BORDER, rounded=True, radius=0.03)
    add_text(slide, 0.72, 4.70, 7.20, 0.30, "核心设计思路：用“数据分层 + 多维切片”解决三大真实痛点", size=11.5, color=C_INK, bold=True)
    add_text(
        slide, 0.72, 5.06, 7.20, 1.65,
        "1. 跨语区校准：实测《怪猎：荒野》简中好评率仅 25.0%，比英文区（81.7%）低 56.6 个百分点；通过引入 language 维度与跨语区长度对齐，区分“地区本地化事故”与“游戏本体问题”。\n"
        "2. 防泄露设计思路：后续建模将刻意屏蔽游玩时长与事后点赞数，仅靠文本与账号习惯识别“云玩家水评”，并结合高时长（30h+）差评挖掘真实痛点。\n"
        "3. 二阶段计划：在已落地的 DWD 湖仓之上完成多维指标聚合、算法对照实验与系统联调展示。",
        size=9.6, color=C_MUTED, line_spacing=1.30
    )

    add_box(slide, 8.35, 4.56, 4.48, 2.30, fill_color=C_SURFACE, border_color=C_TERRA, border_pt=1.1, rounded=True, radius=0.03)
    add_text(slide, 8.55, 4.92, 4.08, 0.55, "感谢各位老师聆听！", size=22, color=C_INK, bold=True, align=PP_ALIGN.CENTER)
    add_line(slide, 9.75, 5.56, 1.28, 0.03, C_TERRA)
    add_text(
        slide, 8.55, 5.75, 4.08, 0.85,
        "第一次答辩汇报完毕\n敬请各位老师批评指正",
        size=11.5, color=C_MUTED, align=PP_ALIGN.CENTER, line_spacing=1.38
    )


def main():
    prs = Presentation()
    prs.slide_width = Inches(13.333)
    prs.slide_height = Inches(7.5)

    build_slide1_cover(prs)
    build_slide2_toc(prs)
    build_slide3_collect(prs)
    build_slide4_hdfs_ingest(prs)
    build_slide5_deploy_nodes(prs)
    build_slide6_webui_verify(prs)
    build_slide7_preprocess(prs)
    build_slide8_local_vs_cluster(prs)
    build_slide9_design(prs)

    prs.save(OUT_PPTX)
    print("Saved PPTX:", OUT_PPTX, "slides:", len(prs.slides))


if __name__ == "__main__":
    main()
