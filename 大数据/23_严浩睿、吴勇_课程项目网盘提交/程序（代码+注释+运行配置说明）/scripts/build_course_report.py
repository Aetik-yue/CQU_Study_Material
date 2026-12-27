# -*- coding: utf-8 -*-
"""
基于官方《大数据架构与技术》课程报告模板生成完整版 Word 课程报告
输出路径：docs/《大数据架构与技术》课程报告_Steam游戏评论大数据平台.docx
"""

import os
import shutil
from PIL import Image
import docx
from docx.enum.table import WD_TABLE_ALIGNMENT, WD_ALIGN_VERTICAL
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_UNDERLINE
from docx.oxml import OxmlElement, parse_xml
from docx.oxml.ns import nsdecls, qn
from docx.shared import Cm, Pt, RGBColor


ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "assets")
DOCS = os.path.join(ROOT, "docs")
os.makedirs(DOCS, exist_ok=True)

# 支持通过环境变量 COURSE_REPORT_TEMPLATE 指定模板路径，默认从上级目录查找官方模板
TEMPLATE_DOCX = os.environ.get(
    "COURSE_REPORT_TEMPLATE",
    os.path.join(os.path.dirname(ROOT), "《大数据架构与技术》课程报告模板.docx"),
)
OUT_DOCX = os.path.join(DOCS, "《大数据架构与技术》课程报告_Steam游戏评论大数据平台.docx")


def set_run_font(run, zh_font="宋体", en_font="Times New Roman", size_pt=12, bold=False, color=None, underline=None):
    run.font.name = en_font
    run.font.size = Pt(size_pt)
    run.bold = bold
    if color is not None:
        run.font.color.rgb = color
    if underline is not None:
        run.underline = underline
    rPr = run._element.get_or_add_rPr()
    rFonts = rPr.find(qn("w:rFonts"))
    if rFonts is None:
        rFonts = OxmlElement("w:rFonts")
        rPr.insert(0, rFonts)
    rFonts.set(qn("w:ascii"), en_font)
    rFonts.set(qn("w:hAnsi"), en_font)
    rFonts.set(qn("w:eastAsia"), zh_font)


def visual_width(s):
    return sum(2 if ord(ch) > 127 else 1 for ch in s)


def fill_cover_field(paragraph, label_text, value_text, target_visual_width=36):
    """保留模板粗下划线样式填充封面字段，按视觉宽度对齐下划线长度"""
    paragraph.text = ""
    r_lbl = paragraph.add_run(label_text)
    set_run_font(r_lbl, zh_font="宋体", en_font="Times New Roman", size_pt=18, bold=False)
    vw = visual_width(value_text)
    rem = max(4, target_visual_width - vw)
    left_pad = rem // 2
    right_pad = rem - left_pad
    padded_val = (" " * left_pad) + value_text + (" " * right_pad)
    r_val = paragraph.add_run(padded_val)
    set_run_font(
        r_val,
        zh_font="宋体",
        en_font="Times New Roman",
        size_pt=18,
        bold=False,
        underline=WD_UNDERLINE.THICK,
    )


def add_heading_1(doc, text, page_break=False):
    if page_break:
        doc.add_page_break()
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(12)
    p.paragraph_format.space_after = Pt(5)
    p.paragraph_format.line_spacing = 1.2
    p.paragraph_format.keep_with_next = True
    r = p.add_run(text)
    set_run_font(r, zh_font="黑体", en_font="Times New Roman", size_pt=15.5, bold=True, color=RGBColor(26, 25, 23))
    return p


def add_heading_2(doc, text):
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(8)
    p.paragraph_format.space_after = Pt(4)
    p.paragraph_format.line_spacing = 1.2
    p.paragraph_format.keep_with_next = True
    r = p.add_run(text)
    set_run_font(r, zh_font="黑体", en_font="Times New Roman", size_pt=13.5, bold=True, color=RGBColor(35, 50, 75))
    return p


def add_body(doc, text, indent=True, bold_prefix=None):
    text = text.replace("`", "")
    p = doc.add_paragraph()
    p.paragraph_format.line_spacing = 1.28
    p.paragraph_format.space_before = Pt(1.5)
    p.paragraph_format.space_after = Pt(3.5)
    if indent:
        p.paragraph_format.first_line_indent = Pt(24)
    if bold_prefix:
        rb = p.add_run(bold_prefix.replace("`", ""))
        set_run_font(rb, zh_font="宋体", en_font="Times New Roman", size_pt=12, bold=True)
    r = p.add_run(text)
    set_run_font(r, zh_font="宋体", en_font="Times New Roman", size_pt=12, bold=False)
    return p


def add_bullet(doc, bold_prefix, text):
    bold_prefix = bold_prefix.replace("`", "")
    text = text.replace("`", "")
    p = doc.add_paragraph()
    p.paragraph_format.line_spacing = 1.28
    p.paragraph_format.space_before = Pt(1.5)
    p.paragraph_format.space_after = Pt(3)
    p.paragraph_format.left_indent = Pt(18)
    r0 = p.add_run("•  " + bold_prefix)
    set_run_font(r0, zh_font="宋体", en_font="Times New Roman", size_pt=12, bold=True)
    r1 = p.add_run(text)
    set_run_font(r1, zh_font="宋体", en_font="Times New Roman", size_pt=12, bold=False)
    return p


def set_cell_borders(cell, top=None, bottom=None, left=None, right=None):
    tcPr = cell._tc.get_or_add_tcPr()
    tcBorders = tcPr.find(qn("w:tcBorders"))
    if tcBorders is None:
        tcBorders = OxmlElement("w:tcBorders")
        tcPr.append(tcBorders)
    for edge, spec in [("top", top), ("bottom", bottom), ("left", left), ("right", right)]:
        el = tcBorders.find(qn(f"w:{edge}"))
        if el is None:
            el = OxmlElement(f"w:{edge}")
            tcBorders.append(el)
        if spec is None:
            el.set(qn("w:val"), "none")
        else:
            sz, color = spec
            el.set(qn("w:val"), "single")
            el.set(qn("w:sz"), str(sz))
            el.set(qn("w:space"), "0")
            el.set(qn("w:color"), color)


def set_cell_shading(cell, fill_hex):
    shading = parse_xml(f'<w:shd {nsdecls("w")} w:fill="{fill_hex}"/>')
    cell._tc.get_or_add_tcPr().append(shading)


def add_three_line_table(doc, caption, headers, rows, col_widths_cm=None, font_size=9.5):
    cap = doc.add_paragraph()
    cap.alignment = WD_ALIGN_PARAGRAPH.CENTER
    cap.paragraph_format.space_before = Pt(6)
    cap.paragraph_format.space_after = Pt(3)
    cap.paragraph_format.keep_with_next = True
    rc = cap.add_run(caption)
    set_run_font(rc, zh_font="黑体", en_font="Times New Roman", size_pt=10.5, bold=True)

    table = doc.add_table(rows=len(rows) + 1, cols=len(headers))
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False

    hdr_cells = table.rows[0].cells
    trPr = table.rows[0]._tr.get_or_add_trPr()
    trPr.append(OxmlElement("w:tblHeader"))
    for j, htxt in enumerate(headers):
        cell = hdr_cells[j]
        if col_widths_cm:
            cell.width = Cm(col_widths_cm[j])
        cell.vertical_alignment = WD_ALIGN_VERTICAL.CENTER
        set_cell_shading(cell, "EEF2F7")
        set_cell_borders(cell, top=(12, "1F2937"), bottom=(6, "1F2937"), left=None, right=None)
        p = cell.paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.space_before = Pt(2.5)
        p.paragraph_format.space_after = Pt(2.5)
        p.paragraph_format.line_spacing = 1.12
        p.paragraph_format.keep_with_next = True
        r = p.add_run(htxt)
        set_run_font(r, zh_font="黑体", en_font="Times New Roman", size_pt=font_size, bold=True)

    n_rows = len(rows)
    for i, row in enumerate(rows):
        cells = table.rows[i + 1].cells
        is_last = (i == n_rows - 1)
        trPr = table.rows[i + 1]._tr.get_or_add_trPr()
        trPr.append(OxmlElement("w:cantSplit"))
        for j, val in enumerate(row):
            cell = cells[j]
            if col_widths_cm:
                cell.width = Cm(col_widths_cm[j])
            cell.vertical_alignment = WD_ALIGN_VERTICAL.CENTER
            if i % 2 == 1:
                set_cell_shading(cell, "FAFBFD")
            set_cell_borders(
                cell,
                top=None,
                bottom=(12, "1F2937") if is_last else (4, "E5E7EB"),
                left=None,
                right=None,
            )
            p = cell.paragraphs[0]
            p.alignment = WD_ALIGN_PARAGRAPH.LEFT if j == 0 else WD_ALIGN_PARAGRAPH.CENTER
            p.paragraph_format.space_before = Pt(2)
            p.paragraph_format.space_after = Pt(2)
            p.paragraph_format.line_spacing = 1.12
            r = p.add_run(str(val))
            set_run_font(r, zh_font="宋体", en_font="Times New Roman", size_pt=font_size, bold=(j == 0))

    sp = doc.add_paragraph()
    sp.paragraph_format.space_before = Pt(0)
    sp.paragraph_format.space_after = Pt(3)
    return table


def add_figure(doc, rel_path, caption, width_cm=14.2, max_height_cm=7.5):
    img_path = os.path.join(ASSETS, rel_path.replace("/", os.sep))
    if not os.path.exists(img_path):
        raise FileNotFoundError(f"Missing image: {img_path}")
    with Image.open(img_path) as im:
        iw, ih = im.size
    ratio = float(iw) / float(ih)
    w_cm = width_cm
    h_cm = w_cm / ratio
    if h_cm > max_height_cm:
        h_cm = max_height_cm
        w_cm = h_cm * ratio

    p_img = doc.add_paragraph()
    p_img.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p_img.paragraph_format.space_before = Pt(4)
    p_img.paragraph_format.space_after = Pt(2)
    p_img.paragraph_format.keep_with_next = True
    r_img = p_img.add_run()
    r_img.add_picture(img_path, width=Cm(w_cm), height=Cm(h_cm))

    p_cap = doc.add_paragraph()
    p_cap.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p_cap.paragraph_format.space_before = Pt(0)
    p_cap.paragraph_format.space_after = Pt(5)
    r_cap = p_cap.add_run(caption)
    set_run_font(r_cap, zh_font="宋体", en_font="Times New Roman", size_pt=10.5, bold=False, color=RGBColor(75, 85, 99))


def configure_body_section_header_footer(sec):
    sec.top_margin = Cm(2.2)
    sec.bottom_margin = Cm(2.2)
    sec.left_margin = Cm(2.6)
    sec.right_margin = Cm(2.6)

    header = sec.header
    header.is_linked_to_previous = False
    hp = header.paragraphs[0]
    hp.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    hr = hp.add_run("《大数据架构与技术》课程报告  |  Steam 游戏评论多源大数据分析平台")
    set_run_font(hr, zh_font="宋体", en_font="Times New Roman", size_pt=9, color=RGBColor(107, 114, 128))

    footer = sec.footer
    footer.is_linked_to_previous = False
    fp = footer.paragraphs[0]
    fp.alignment = WD_ALIGN_PARAGRAPH.CENTER
    r1 = fp.add_run("第 ")
    set_run_font(r1, zh_font="宋体", en_font="Times New Roman", size_pt=9, color=RGBColor(107, 114, 128))
    fldSimple = OxmlElement("w:fldSimple")
    fldSimple.set(qn("w:instr"), "PAGE")
    fp._p.append(fldSimple)
    r2 = fp.add_run(" 页")
    set_run_font(r2, zh_font="宋体", en_font="Times New Roman", size_pt=9, color=RGBColor(107, 114, 128))


def main():
    shutil.copy2(TEMPLATE_DOCX, OUT_DOCX)
    doc = docx.Document(OUT_DOCX)

    # 1. 保留封面 P00~P13，删除模板后面提纲/示例段落 (P14~P30)
    for p in list(doc.paragraphs[14:]):
        el = p._element
        el.getparent().remove(el)

    # 2. 填全封面个人与课程信息（保持模板粗下划线样式）
    fill_cover_field(doc.paragraphs[6], "学    院：", "计算机学院", target_visual_width=34)
    fill_cover_field(doc.paragraphs[7], "专业班级：", "计科03班，计卓02班", target_visual_width=34)
    fill_cover_field(doc.paragraphs[8], "年    级：", "大三", target_visual_width=34)
    fill_cover_field(doc.paragraphs[9], "姓    名：", "严浩睿，吴勇", target_visual_width=34)
    fill_cover_field(doc.paragraphs[10], "学    号：", "20240395，20241590", target_visual_width=34)

    doc.paragraphs[11].text = ""
    r_dt = doc.paragraphs[11].add_run("完成时间：   2026   年   12   月   09   日")
    set_run_font(r_dt, zh_font="宋体", en_font="Times New Roman", size_pt=18, bold=False)

    # 删除封面多余空白段落，确保封面严谨落在一页内
    blank_indices = [i for i in range(2, 14) if not doc.paragraphs[i].text.strip()]
    for idx in reversed(blank_indices[2:]):
        el = doc.paragraphs[idx]._element
        el.getparent().remove(el)

    # 开启带页眉页脚的正文节（仅封面后换页，正文各章紧凑衔接不留大块空白）
    sec_body = doc.add_section()
    configure_body_section_header_footer(sec_body)

    # 题目与摘要
    p_title = doc.add_paragraph()
    p_title.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p_title.paragraph_format.space_before = Pt(2)
    p_title.paragraph_format.space_after = Pt(6)
    p_title.paragraph_format.line_spacing = 1.25
    rt = p_title.add_run("Steam 游戏评论多源大数据分析平台\n")
    set_run_font(rt, zh_font="黑体", en_font="Times New Roman", size_pt=17.5, bold=True, color=RGBColor(17, 24, 39))
    rt_sub = p_title.add_run("——跨语区口碑脱水、水军挖掘与高时长痛点诊断")
    set_run_font(rt_sub, zh_font="黑体", en_font="Times New Roman", size_pt=13.5, bold=True, color=RGBColor(55, 65, 81))

    add_body(
        doc,
        "针对 Steam 商店单一好评率易受低时长“云玩家”短评、跨作复制水军及不同语言区评价标准差异干扰的业务痛点，"
        "本项目设计并落地了一套“华为云双节点分布式湖仓 + 本地 RTX 4060 深度语义计算”云边协同大数据决策平台。"
        "项目基于 Steam 官方免登录接口采集 30 款代表作、5 大语区共计 371,097 条评论及静态维表、官方补丁与在线人数数据，"
        "在华为云双节点（Hadoop 2.8.5 + Spark 2.4.4 + Python 3.6.8 + MySQL 8.0）完成 PySpark 六维质控清洗（留存 367,646 条）、"
        "Snappy Parquet 分区存储（压缩 65.16%、查询提速 5.05×）、Local vs 集群压测（加速 12.20×）、MinHashLSH 水军挖掘与 RDD PageRank 图计算；"
        "并在本地 GPU 完成 7 模型跨范式防泄露消融实验、58,730 条 30h+ 硬核差评 6 维 ABSA 聚类、IVF-128/RRF 混合向量检索（Recall@10=89.95%）及 Structured Streaming 准实时预警，"
        "最终通过 MySQL 10 张核心业务表驱动 Flask + ECharts 四模块决策大屏，形成从数据治理到制作人研发决策的完整闭环。",
        indent=True, bold_prefix="摘  要："
    )

    # =========================================================================
    # 一、小组成员分工与总体架构
    # =========================================================================
    add_heading_1(doc, "一、小组成员分工与总体架构")
    add_body(
        doc,
        "为兼顾大数据全栈开发的工程广度与算法深度，严浩睿与吴勇两位成员采取“数据契约先行、云边算力解耦”的并行协作模式："
        "一方统筹华为云跨账号双节点集群运维与安全加固、HDFS 分区湖仓建设、PySpark 六维自动化质控、Spark SQL 业务聚合入库 MySQL 8.0、"
        "MinHashLSH/PageRank/MLlib/流式预警以及 Flask 后端与课程报告统稿；另一方主攻 5 源多语区异步采集、双人盲标集构建、"
        "本地 RTX 4060 深度学习消融、6 维 ABSA 聚类与向量检索压测及 ECharts 前端交互页面，双方以严格的 Parquet/JSON Schema 契约实现零冲突并行交付。"
    )

    add_three_line_table(
        doc,
        "表 1-1  小组成员并行分工与核心交付物清单",
        ["成员角色", "负责核心模块", "主要工程产出与验收证据"],
        [
            [
                "成员 A（数据 + GPU 算法 + 前端）",
                "5 源多语区异步采集、100 条 4 分类盲标 A、本地 RTX 4060 深度模型（LightGBM / TextCNN / BiGRU / Transformer）与 6 维 ABSA / 向量压测、ECharts 前端",
                "371,097 条脱敏 JSONL、盲标集 A、7 模型 5 组消融报告、5.87 万痛点向量库与 4-Tab 决策页面",
            ],
            [
                "成员 B（集群 + Spark 批流 + 后端）",
                "华为云双节点运维与安全加固、HDFS ODS/DWD 分区 Parquet、PySpark 六维质控与盲标 B、Spark SQL 业务表入 MySQL 8.0、LSH/PageRank/MLlib/流预警、Flask 后端",
                "双节点 7 进程与 WebUI 验收图、Local vs 集群 12.20× 压测报告、Kappa=0.8116、MySQL 10 表合拢与课程报告",
            ],
        ],
        [4.0, 6.2, 5.6], font_size=9.3
    )

    add_body(
        doc,
        "在总体架构设计上，项目并未将深度学习硬塞入资源受限的云端集群，而是基于两项现实工程约束选择了如图 1-1 所示的云边协同 Lambda 架构："
        "一方面，云端两台虚拟机运行 CentOS 8.2 与 Python 3.6.8，且 Slave01 仅配 4 GB 内存（Spark Executor 上限 1 GB），无法满足 PyTorch 2.6、CUDA 12.4 与高维向量索引的算力与环境依赖；"
        "另一方面，全量历史批清洗需要数据本地性保障吞吐，而准实时差评预警与在线毫秒级检索要求低延迟响应。因此，架构将分布式存储、ETL、图挖掘与流预警留在云端 Spark 湖仓，"
        "将神经网络表征与向量检索下沉至本地 RTX 4060，中间通过标准化的 HDFS Parquet 与 MySQL 8.0 业务表衔接，继而引出第二章的跨账号双节点平台搭建。"
    )

    add_figure(
        doc,
        "perf/fig_p6_lambda_architecture.png",
        "图 1-1  端到端云边协同 Lambda 架构图（云端双节点 + 本地 RTX 4060）",
        width_cm=14.4, max_height_cm=7.4
    )

    # =========================================================================
    # 二、平台搭建
    # =========================================================================
    add_heading_1(doc, "二、平台搭建")
    add_heading_2(doc, "2.1 华为云跨账号双节点与边端环境配置")
    add_body(
        doc,
        "分布式批流湖仓底座部署于华为云两台分属不同账号的 CentOS 8.2 云主机上（表 2-1）：Master（公网 121.36.41.238，内网 192.168.0.185，8 GB RAM / 60 GB 磁盘）"
        "承担 HDFS NameNode/SecondaryNameNode、YARN ResourceManager、Spark Master 与 MySQL 8.0；"
        "Slave01（公网 120.46.86.255，内网 192.168.0.19，4 GB RAM / 40 GB 磁盘）运行 DataNode、NodeManager 与 Spark Worker（受内存上限约束配置 SPARK_WORKER_CORES=1、SPARK_WORKER_MEMORY=1g）。"
        "本地 Windows + RTX 4060 GPU 节点则专注深度语义训练与毫秒级向量索引构建。"
    )

    add_three_line_table(
        doc,
        "表 2-1  华为云双节点与本地 GPU 云边协同环境配置表",
        ["节点 / 层级", "核心软件栈与版本", "资源配置与运行角色", "关键兼容与安全调优"],
        [
            ["云端 Master", "CentOS 8.2, OpenJDK 1.8.0_312, Hadoop 2.8.5, Spark 2.4.4, MySQL 8.0.26", "8 GB RAM / 60 GB 磁盘；NN, SNN, RM, Master, MySQL", "白名单安全组；MySQL InnoDB 缓存 256M 且监听 127.0.0.1"],
            ["云端 Slave01", "CentOS 8.2, OpenJDK 1.8.0_312, Hadoop 2.8.5, Spark 2.4.4", "4 GB RAM / 40 GB 磁盘；DN, NM, Worker (1C / 1g)", "双节点 Python 3.6.8 + jieba 0.42.1 + numpy 1.19.5 对齐"],
            ["本地 GPU 边端", "Windows + Python 3.11 + CUDA 12.4 + PyTorch 2.6 + LightGBM", "NVIDIA GeForce RTX 4060 Laptop GPU", "解耦 Python 3.6.8 与深度学习环境冲突，消费 HDFS/MySQL 导出物"],
        ],
        [2.6, 4.7, 3.8, 4.7], font_size=9.2
    )

    add_heading_2(doc, "2.2 跨账号云网避坑排障与集群验收")
    add_body(
        doc,
        "由于 Master 与 Slave01 分处不同华为云账号，默认私网段相互隔离，直接按传统单账号内网集群配置会触发严重通信故障。团队按“问题定位 → 配置重构 → 实机验收”闭环解决了三类核心难题："
        "（1）针对跨账号私网不通导致 HDFS 写块失败，在双机 /etc/hosts 严格执行“本机填内网 IP、对端填公网 IP”策略，并在 hdfs-site.xml 中开启 dfs.client.use.datanode.hostname=true 与 dfs.datanode.use.datanode.hostname=true，强制按主机名走公网通道；"
        "（2）针对运行 MinHashLSH 等 Shuffle 密集任务时出现的 NoRouteToHostException，排查发现 SPARK_LOCAL_IP=slave01 会被解析为对端不可达的私网 IP 192.168.0.19，将其替换为 SPARK_LOCAL_HOSTNAME 后彻底根治；"
        "（3）在安全与数据库侧，收紧华为云安全组为节点互信白名单，将 MySQL 8.0 的 innodb_buffer_pool_size 限制为 256M 以防挤占 Spark Driver 内存，并显式启用 mysql_native_password 兼容 Python 3.6.8 下的 PyMySQL==1.0.2。"
        "图 2-1 至图 2-4 依次验证了双节点 7 大守护进程就绪、HDFS 39.12 GB 容量上线、Spark 分布式 jieba 冒烟成功及 MySQL 8.0 稳定运行，为第三章大规模多源数据入湖奠定了可靠底座。"
    )

    add_figure(
        doc,
        "cluster/01_双节点JPS进程验收_master与slave01.png",
        "图 2-1  双节点 JPS 7 大核心守护进程同屏验收（Master 4 进程 + Slave01 3 进程）",
        width_cm=10.6, max_height_cm=6.8
    )
    add_figure(
        doc,
        "cluster/05_WebUI_HDFS_Overview概览.png",
        "图 2-2  HDFS WebUI (:50070) 概览状态（Active、SafeMode OFF、总容量 39.12 GB）",
        width_cm=14.2, max_height_cm=6.8
    )
    add_figure(
        doc,
        "cluster/07_WebUI_Spark_Master与冒烟任务.png",
        "图 2-3  Spark Master WebUI (:8080) 状态及分布式 jieba 冒烟任务（FINISHED）",
        width_cm=14.2, max_height_cm=5.8
    )
    add_figure(
        doc,
        "cluster/10_MySQL8.0内存调优_256M与启动状态.png",
        "图 2-4  Master 节点 MySQL 8.0 内存限制调优（256M）及服务启动验收",
        width_cm=13.0, max_height_cm=6.2
    )

    # =========================================================================
    # 三、数据集
    # =========================================================================
    add_heading_1(doc, "三、数据集")
    add_heading_2(doc, "3.1 业务痛点驱动的多源星型数仓与五语区采集")
    add_body(
        doc,
        "在 Steam 商店实际评价生态中，仅依赖单一全站平均好评率（本数据集总样本原始好评率 77.25%）会掩盖三类严重的决策失真（图 3-1）："
        "第一，低时长“云玩家”情绪化刷评、退款差评与 ASCII 盲文点阵制造大量表面噪声；"
        "第二，58,708 条（本地重跑复核 58,730 条）30 小时以上硬核玩家的深层痛点差评被海量短评稀释，研发团队难以定位真正导致老玩家退坑的诱因；"
        "第三，跨语区评价存在剧烈的结构性“剪刀差”——《怪物猎人：荒野》简中区好评率仅 25.0%，较英文区（81.7%）低 56.6 个百分点；"
        "而《绝地潜兵 2》因外服锁区风波出现罕见反转（简中 41.2% 高于英文 27.4%）；同时《无人深空》脱水玩家评分反超 Metacritic 媒体分 +32.45%，《龙之信条 2》则出现媒体 88 分 vs 脱水玩家 60.2% 的巨大背离。"
    )

    add_figure(
        doc,
        "data_samples/fig_p1_scissors_gap.png",
        "图 3-1  基于 371,097 条五语区真实评论与 Metacritic 媒体分的跨语区“剪刀差”实证",
        width_cm=14.4, max_height_cm=7.2
    )

    add_body(
        doc,
        "为从源头破解上述信息失真，项目摒弃了单表爬取方案，设计了以核心评论事实表为枢纽、关联游戏静态/媒体维表、官方补丁公告流、CCU 在线人数与第三方压测集市的 5 源异构星型数仓（图 3-2）。"
        "在采集策略上，团队利用双机（PC-A + PC-B）零重叠分片异步爬虫，针对 30 款代表性作品（覆盖口碑逆袭、优化/锁区翻车、长线网游、国产热点与买断神作五大分组）实施五语区定向分页采样——从而规避 Steam 接口 language=all 下英文样本挤占中文样本的缺陷。"
        "所有作者 SteamID 在落地前即做 SHA-256 脱敏哈希，原始文件统一以 UTF-8 JSON Lines（.jsonl）格式存入 HDFS，从根源上杜绝评论正文中的换行符、双引号与 4 字节 Emoji 导致的 Spark CSV 列错位问题。"
    )

    add_heading_2(doc, "3.2 五语区入湖规模分布与数据治理需求")
    add_body(
        doc,
        "全量采集共入湖 371,097 条原始评论及 30 款游戏维表、2,477 条官方补丁记录，表 3-1 统计了各语区入湖规模与结构差异，图 3-3 展示了 HDFS ODS 原始层目录上传核验（总计 384.2 MB）。"
        "统计数据揭示了一个关键现象：不同语区的评论篇幅与评测时长存在显著量纲差异，例如日文区 P50 长度达 50 字，是英文区（8 词）的 6.25 倍；简中区、日文区、繁中区原始好评率明显低于英文区与韩文区。"
        "此外，原始 JSONL 尚存在官方接口字符串型数值、游玩时长倒挂、ASCII 盲文刷屏等问题，因此必须在第四章通过 PySpark 进行六维自动化质控清洗与尺度对齐，方可进入下游建模与性能压测。"
    )

    add_three_line_table(
        doc,
        "表 3-1  全量数据集五语区定向配比与 ODS 入湖规模统计",
        ["语区 (language)", "原始条数", "占比", "清洗后条数", "好评率", "评测均时长", "P50 / 均值长度"],
        [
            ["schinese（简中）", "249,333", "67.19%", "246,894", "75.37%", "291.98 h", "10 / 46.30 字"],
            ["english（英文）", "85,662", "23.08%", "85,362", "83.62%", "297.95 h", "8 / 35.70 词"],
            ["japanese（日文）", "24,875", "6.70%", "24,403", "73.05%", "237.64 h", "50 / 185.67 字"],
            ["tchinese（繁中）", "5,603", "1.51%", "5,508", "71.84%", "235.23 h", "11 / 42.39 字"],
            ["koreana（韩文）", "5,624", "1.52%", "5,479", "81.73%", "188.41 h", "14 / 53.62 字"],
            ["合计 / 维表配套", "371,097 条", "100.00%", "367,646 (99.07%)", "77.25%", "—", "含 30 款游戏 + 2,477 条补丁"],
        ],
        [2.7, 1.9, 1.65, 2.35, 1.65, 2.05, 3.1], font_size=9.1
    )

    add_figure(
        doc,
        "data_samples/fig_p2_five_lang_schema.png",
        "图 3-2  5 源异构星型数仓 Schema 拓扑与 30 款五语区定向采集配比",
        width_cm=14.4, max_height_cm=7.2
    )
    add_figure(
        doc,
        "data_samples/03_HDFS入湖上传与目录核验_ods.png",
        "图 3-3  HDFS ODS 原始层入湖上传与容量核验（/steam/ods/reviews 384.2 MB）",
        width_cm=12.4, max_height_cm=6.2
    )

    # =========================================================================
    # 四、测试案例运行过程及结果
    # =========================================================================
    add_heading_1(doc, "四、测试案例运行过程及结果")
    add_body(
        doc,
        "围绕“数据可信度、架构性能增益与端到端业务交付”三个工程维度，团队依次开展了 PySpark 六维质控与盲标一致性测试、HDFS 存储与 Local/集群计算压测、以及 MySQL 业务合拢与 Web 决策平台实机联调。"
    )

    add_heading_2(doc, "4.1 数据可信度测试：PySpark 六维质控与双人 4 分类盲标")
    add_body(
        doc,
        "在集群端运行 spark/spark_clean_qc.py（兼容 Python 3.6.8 与 Spark 2.4.4），对 371,097 条原始数据执行六维自动化质量检验与治理（图 4-1）："
        "（1）完整性：显式 cast 修复字符串型 weighted_vote_score，主键值与语区非空率达 100%，正文非空率 99.76%；"
        "（2）唯一性：按 recommendationid 全局去重后条数保持 371,097 条，验证双机分片零重叠；"
        "（3）一致性：修正 7 条评测时长倒挂记录，并结合 author_last_played 与 7 天安全窗构造永久弃坑标签 is_churned_after_review（检出 70,325 条）；"
        "（4）有效性：剔除空文本及非法负值 3,451 条，留存 367,646 条（99.07%）；对 4,655 条 Unicode 盲文点阵（\\u2800-\\u28ff）与高频复读刷屏先打标再清理，对极长高时长硬核玩家仅打分位标记而不误删；"
        "针对日文与英文 6.25 倍篇幅差异，构造跨语区规范化长度 review_unit_len（中日韩按有效字符、英文按词数）并按语区中位数归一化，消除长度偏置；"
        "（5）准确性：分层抽取 100 条样本进行双人背靠背 4 分类盲标（0=玩梗/ASCII噪声、1=云玩家/浅尝宣泄、2=建设性好评、3=高时长真爱痛点差评），"
        "实测 4 分类一致率 86.0%、Cohen's Kappa 达 0.8116（Almost Perfect 级别，图 4-2），86 条一致样本沉淀为独立金标集，验证弱监督规则准确率达 93.02%；"
        "（6）时效覆盖：广播 2,477 条 dim_patches 并用 bisect_right 计算距最近补丁天数，53.64% 评论落在官方补丁后 30 天内，为后续因果洞察提供时序依据。"
    )

    add_figure(
        doc,
        "qc/fig_p3_six_dim_qc.png",
        "图 4-1  PySpark 六维自动化数据质量评估结果与五语区长度尺度对齐实证",
        width_cm=14.4, max_height_cm=7.2
    )
    add_figure(
        doc,
        "qc/fig_p3_kappa_confusion.png",
        "图 4-2  100 条分层样本双人 4 分类盲标混淆矩阵（κ = 0.8116）与分歧复核",
        width_cm=14.4, max_height_cm=7.2
    )

    add_heading_2(doc, "4.2 架构性能压测：ODS/DWD 存储格式与 Local vs 集群对比")
    add_body(
        doc,
        "在确保两次运行六维清洗结果完全严格一致的前提下，团队在双节点开展两组全量对比压测，以量化验证分布式列式湖仓的工程必要性（表 4-1、图 4-3）："
        "（1）存储与分区压测：DWD 层按 (appid, review_year) 分区的 Snappy Parquet 仅占 133.85 MB，较 ODS Raw JSONL（384.20 MB）节省 65.16% 存储空间；"
        "在筛选《赛博朋克 2077》2024 年后分五语区聚合的同款查询中，因列式裁剪与分区下推避免扫描无关 review_text 列，耗时由 10.265 秒降至 2.034 秒（提速 5.05×）。"
        "（2）计算模式压测：同为 1 Core 对全量 371,097 条评论执行清洗与落盘，local[1] 在 Master 单机运行因被迫跨公网拉取并回写 Slave01 数据块，耗时高达 1406.93 秒（23 分 27 秒）；"
        "而集群模式（spark://master:7077）依托 Data Locality（移动计算而非移动数据）直接在 Slave01 本地读写，端到端仅需 115.33 秒（1 分 55 秒），实现 12.20× 加速（耗时下降 91.80%）。"
    )

    add_three_line_table(
        doc,
        "表 4-1  ODS/DWD 存储格式压测与 Local vs 双节点集群计算压测实测表",
        ["压测类别", "对比方案 / 运行模式", "占用空间 / 配置", "耗时 (秒)", "对比收益"],
        [
            ["存储格式压测", "Raw JSONL (ODS)", "384.20 MB", "10.265 s", "1.00× 基准"],
            ["存储格式压测", "无分区 Snappy Parquet", "130.11 MB", "2.211 s", "省 66.13% · 查询快 4.64×"],
            ["存储格式压测", "分区 Snappy Parquet (appid, year)", "133.85 MB", "2.034 s", "省 65.16% · 查询快 5.05×"],
            ["计算模式压测", "Local 单机模式 (local[1])", "Driver 2g (Master)", "1406.93 s", "1.00× 基准"],
            ["计算模式压测", "双节点集群 (spark://master:7077)", "Driver 2g / Exec 1g (1C)", "115.33 s", "12.20× 加速（耗时降 91.80%）"],
        ],
        [2.6, 4.4, 3.1, 2.0, 3.3], font_size=9.1
    )

    add_figure(
        doc,
        "perf/fig_p5_lakehouse_benchmarks.png",
        "图 4-3  ODS/DWD 分区 Parquet 压缩加速比与 Local vs 双节点集群全量 ETL 压测对比",
        width_cm=14.4, max_height_cm=7.2
    )

    add_heading_2(doc, "4.3 业务落地测试：MySQL 10 表合拢与 Web 平台实机运行")
    add_body(
        doc,
        "由于 Spark 2.4.4 JDBC 驱动在处理 4 字节 Emoji 与日韩混合字符集时易发生截断报错，项目采用“Spark 聚合导出紧凑 JSON + Python PyMySQL 指定 charset='utf8mb4' 幂等写入”方案，"
        "成功将云端离线统计、图挖掘、本地 GPU ABSA 痛点分析与流式告警全量合拢至 MySQL steam_analytics 10 张核心业务表（图 4-4）："
        "game_overview_debiased（29）、language_region_stats（108）、playtime_bucket_stats（210）、patch_timeline_impact（5,471）、"
        "aspect_painpoint_radar（720）、aspect_painpoint_drift（1,006）、painpoint_churn_matrix（180）、purchase_and_dev_stats（144）、"
        "spam_cluster_and_graph（169）及 realtime_bombing_alerts（80）。"
    )
    add_body(
        doc,
        "基于上述 10 张业务表与毫秒级向量索引接口，Flask + ECharts 四模块决策平台已实现全链路联调（图 4-5 至图 4-8）："
        "模块一直观对比各作脱水前后口碑落差与跨语区剪刀差；模块二利用四象限图定位“高弃坑率致命痛点”并联动 6 小时滑窗留存危机告警；"
        "模块三在屏蔽游玩时长与点赞数的前提下，对新入评论毫秒级输出四分类含金量诊断及历史相似原声对照；模块四融合聚合指标与语义召回原声，秒级生成面向游戏制作人的 P0/P1 修复建议简报。"
        "Web 平台所依赖的防泄露鉴评、水军识别、痛点归因与脱水预警等核心算法原理，将在第五章展开详细设计与消融验证。"
    )

    add_figure(
        doc,
        "qc/01_MySQL验收_6张业务表行数统计.png",
        "图 4-4  云端 MySQL 8.0 steam_analytics 核心业务表入库行数验收截图",
        width_cm=12.4, max_height_cm=6.2
    )
    add_figure(
        doc,
        "demo/demo_tab1_dashboard.png",
        "图 4-5  Web 平台模块一：口碑脱水对比与跨语区评价差异（简中 vs 英文）全景大屏",
        width_cm=14.0, max_height_cm=7.2
    )
    add_figure(
        doc,
        "demo/demo_tab2_painpoints.png",
        "图 4-6  Web 平台模块二：6 大研发痛点 × 永久弃坑率四象限与 6h 滑窗留存危机预警",
        width_cm=14.0, max_height_cm=7.2
    )
    add_figure(
        doc,
        "demo/demo_tab3_online_predict.png",
        "图 4-7  Web 平台模块三：无时长/无点赞防泄露在线评论含金量诊断与相似原声参照",
        width_cm=14.0, max_height_cm=7.2
    )
    add_figure(
        doc,
        "demo/demo_tab4_rag_copilot.png",
        "图 4-8  Web 平台模块四：结合聚合指标与语义原声召回的 AI 制作人版本诊断决策简报",
        width_cm=14.0, max_height_cm=7.2
    )

    # =========================================================================
    # 五、算法设计
    # =========================================================================
    add_heading_1(doc, "五、算法设计")
    add_body(
        doc,
        "针对 Steam 评论分析中“新评缺时长难鉴伪、跨作水军隐蔽、长评痛点难归因、突发差评难预警”四大核心难点，本章设计了一套“源头鉴伪 → 团伙去伪 → 深度归因与检索 → 全局脱水与预警”的四级递进算法体系。"
    )

    add_heading_2(doc, "5.1 源头鉴伪：评测生态四分类与双重防泄露消融")
    add_body(
        doc,
        "新评论刚发表时既无足够累计游玩时长，也无社区点赞数；若模型训练依赖这些未来/事后特征，线上推理必然失真（即特征泄露）。"
        "为此，团队在云端 Spark MLlib（LogisticRegression、RandomForestClassifier、GBTClassifier 4 路 OvR）与本地 RTX 4060（Sklearn LR/RF、LightGBM、TextCNN-TabFusion、BiGRU-Attention-TabFusion、Transformer-TabFusion）构建跨范式对比实验。"
        "工程上严格从训练池剔除 100 条盲标样本 ID，仅以 86 条双人一致样本作为独立金标集（Human Gold），采用 CountVectorizer(2500)+IDF（树模型前加 ChiSqSelector(250) 并剥离 Spark 2.4.4 脏 Nominal 元数据防崩溃）。"
        "通过设计 G1~G5 五组递进消融——重点让 G3 组同时屏蔽 playtime_* 与 votes_up/weighted_vote_score 模拟真实线上发表瞬间，并与剔除 language 的 G4 组定量对照（表 5-1、图 5-1）："
        "结果表明，纯文本组 G5 上 TextCNN 金标 Macro-F1 达 0.7887（AUC 0.9928），领先 LightGBM（0.7056）+8.31 个百分点；"
        "而在严苛的双重防泄露线上组 G3 上，LightGBM（0.8069）、Spark MLlib LR（0.8087）与 Transformer（0.7908）仍保持强泛化力且单条推理低于 0.04 ms，证明模型不靠时长捷径即可精准拦截云玩家噪声。"
    )

    add_three_line_table(
        doc,
        "表 5-1  跨范式核心模型在 86 条盲标金标集与 6,936/6,917 弱测试集上的消融实测结果",
        ["运行平台与模型", "特征消融组", "训练耗时", "弱测试 Macro-F1", "金标 Macro-F1", "金标 ROC-AUC"],
        [
            ["Spark MLlib LR", "G1_full（全特征）", "20.83 s", "0.8273", "0.8263", "0.9719"],
            ["Spark MLlib LR", "G3_no_leak_with_lang", "20.58 s", "0.7682", "0.8087", "0.9735"],
            ["Spark MLlib RF (ChiSq250)", "G1_full（全特征）", "16.05 s", "0.8657", "0.8328", "0.9840"],
            ["Spark MLlib GBT (4 路 OvR)", "G1_full（全特征）", "278.92 s", "0.8800", "0.7559", "0.9556"],
            ["RTX 4060 LightGBM", "G1_full（全特征）", "10.41 s", "0.9344", "0.8519", "0.9895"],
            ["RTX 4060 LightGBM", "G3_no_leak_with_lang", "9.34 s", "0.8329", "0.8069", "0.9333"],
            ["RTX 4060 TextCNN-TabFusion", "G1_full（全特征）", "19.74 s", "0.9219", "0.8864", "0.9636"],
            ["RTX 4060 TextCNN-TabFusion", "G3_no_leak_with_lang", "18.19 s", "0.8310", "0.7877", "0.9625"],
            ["RTX 4060 TextCNN-TabFusion", "G5_text_only（纯文本）", "15.78 s", "0.6911", "0.7887", "0.9928"],
            ["RTX 4060 Transformer-TabFusion", "G3_no_leak_with_lang", "28.76 s", "0.8244", "0.7908", "0.9658"],
        ],
        [4.0, 3.8, 1.6, 2.1, 2.0, 2.0], font_size=8.9
    )

    add_figure(
        doc,
        "algo/fig_s4_models_ablation.png",
        "图 5-1  跨范式多模型 5 组双重防泄露消融对标与 TextCNN 贝叶斯置信脱水幅度 Top-10",
        width_cm=14.4, max_height_cm=7.2
    )

    add_heading_2(doc, "5.2 团伙去伪：分布式水军挖掘（MinHashLSH）与二部图 PageRank")
    add_body(
        doc,
        "单条文本分类无法识别“语法正常但跨作批量复制粘贴”的模板水军。为此，spark/spark_lsh_graph.py 对规范化评论构建 3-gram Shingles（过滤 <5 字符短评及 numNonzeros()==0 零向量以规避 Spark 2.4.4 MinHashLSH 崩溃），"
        "设 numHashTables=5 与 Jaccard 相似度 >= 0.75 并结合并查集求解连通分量，成功挖掘出 80 条复读集群记录与 5,948 条惩罚文本权重字典（如“伟大无需多言”跨 20 作命中 1,011 条、“rnm，退钱！”跨 11 作差评率 95.5%）。"
        "同时，在 14,638 个节点构成的“脱敏作者—游戏”二部图上通过 PySpark RDD 手写 10 轮幂迭代 PageRank（无外部 graphframes 依赖），"
        "识别出跨作活跃鉴赏家与高频差评枢纽账号，并揭示了“嘴硬真香党（打差评后仍续玩 50h+）”现象（如《命运 2》达 68.7%，图 5-2）。"
    )

    add_figure(
        doc,
        "algo/fig_s3_lsh_pagerank.png",
        "图 5-2  MinHashLSH 跨作复读水军簇、二部图 PageRank 枢纽排行与“嘴硬真香率”挖掘",
        width_cm=14.4, max_height_cm=7.2
    )

    add_heading_2(doc, "5.3 深度归因与毫秒检索：6 维 ABSA 痛点聚类与向量压测")
    add_body(
        doc,
        "剔除云玩家与复读水军后，核心矛盾聚焦于 58,730 条 30h+ 硬核真爱差评“究竟在骂什么、哪类问题最致命”。"
        "团队在 RTX 4060 上将 TextCNN-G3 语义表示与 TF-IDF SVD-128 融合抽取 128 维向量，经 K-Means++ 拐点扫描（图 5-3）发现在 k=6 时 SSE 骤降 4,005.5（37,389.89 → 33,384.36）且 Cosine 轮廓系数跳升至 0.2475（+0.0519 最大边际拐点），"
        "从而稳健归因至 6 大研发痛点维度。联合 is_churned_after_review 标签分析后，团队得出“频次 ≠ 杀伤力”的关键结论：传统舆情最常讨论的性能优化（25.0%）与联机反作弊（21.8%）评后仍续玩中位达 28~30h（永久弃坑率约 14%），"
        "真正触发老玩家立刻永久退坑的头号杀手是“数值与平衡”（弃坑率 32.40%，评后仅再玩 5.4h）与“玩法与内容”（弃坑率 24.76%）。"
    )
    add_body(
        doc,
        "为支撑模块三、四的在线原声精准召回，团队在 58,730 条痛点向量库上开展了索引与检索策略压测（图 5-4）：在 IVF-128 ANN 索引的参数权衡中，nprobe=16 在 Recall@10 达 89.95% 的同时将 P99 延迟压至 12.738 ms；"
        "在 60 条实测痛点查询对比中，RRF 倒数融合混合检索 Top-5 同痛点命中率达 46.0%，较纯词法 BM25（33.0%）绝对提升 +13.0%（相对提升 +39.4%）。"
    )

    add_figure(
        doc,
        "algo/fig_s4_absa_elbow_churn.png",
        "图 5-3  58,730 条硬核差评 K-Means++ 聚类拐点曲线与 6 维痛点 × 永久弃坑率排行",
        width_cm=14.4, max_height_cm=7.0
    )
    add_figure(
        doc,
        "perf/fig_s4_retrieval_bench.png",
        "图 5-4  5.87 万痛点向量库 IVF-128 参数权衡与 BM25/Dense/RRF 混合检索对比",
        width_cm=14.4, max_height_cm=7.0
    )

    add_heading_2(doc, "5.4 全局收束：贝叶斯置信脱水评分与 Structured Streaming 实时预警")
    add_body(
        doc,
        "在完成源头鉴伪与团伙去伪后，系统将 5.1 输出的有效评测概率 P_valid(x_i)、5.2 输出的 LSH 复读惩罚因子 beta_non_dup，连同对数饱和游玩时长 log2(1 + min(t_i, 500))、"
        "购买渠道可信度系数 alpha_purchase 及贝叶斯先验平滑项 (m, mu_0=0.7718) 统一融合为可解释贝叶斯置信脱水公式，抑制小样本抖动并剥离免费网游与外挂灾区水分（如《Apex Legends》由 73.46% 脱水至 48.50%）。"
        "在流计算侧，基于 Spark 2.4.4 Structured Streaming（Event-Time + 2h Watermark + 6h 滑动窗口 / 1h 步长）按真实时间戳回放评论流，"
        "构建“Alarm A 短时刷屏轰炸 vs Alarm B 核心留存危机”双层预警引擎（图 5-5），全量回放共触发 80 次高危告警（以《绝地潜兵 2》40 次 30h+ 硬核差评危机为主导，单窗最高 204 条硬核差评、差评率 95.0%），实现离线脱水与实时预警的完美闭环。"
    )

    add_figure(
        doc,
        "demo/fig_s4_streaming_alerts.png",
        "图 5-5  Structured Streaming Event-Time 滑动窗口双层预警频次与 Top-12 高危窗口",
        width_cm=14.4, max_height_cm=7.0
    )

    # =========================================================================
    # 六、课程总结
    # =========================================================================
    add_heading_1(doc, "六、课程总结")
    add_body(
        doc,
        "本项目完整走通了“5 源多语区异步采集 → 华为云双节点 HDFS/Spark 批流湖仓 → MySQL 8.0 业务落地 → 本地 RTX 4060 深度语义与向量检索 → Flask + ECharts 决策平台”的全栈大数据工程闭环，核心收获可凝练为以下三点："
    )
    add_bullet(
        doc,
        "1. 分布式架构理论在真实踩坑中落地验证：",
        "面对跨账号云主机私网隔离、SPARK_LOCAL_IP 跨网路由失效、ChiSqSelector 脏元数据及 MinHashLSH 零向量异常，团队不仅完成了工程排障，更以同 1 Core 条件下 12.20×（1406.93s vs 115.33s）的清洗加速比和 5.05× 的分区 Parquet 查询提速，实证了“移动计算而非移动数据”与列式分区裁剪的理论价值。"
    )
    add_bullet(
        doc,
        "2. 杜绝“特征泄露”与尺度偏置的科学建模观：",
        "在评价质量识别中严格剔除游玩时长与事后投票等未来特征（G3 组），并针对跨语区 6.25 倍篇幅差异设计相对长度对齐，确保模型在新评发表瞬间具备真实的线上泛化与拦截能力。"
    )
    add_bullet(
        doc,
        "3. 云边协同破局异构硬件与环境约束：",
        "针对云端 Python 3.6.8 与 1 GB Executor 内存限制，采用云端负责分布式批流湖仓、本地 GPU 负责深度融合与毫秒级检索的解耦架构，既保障集群零 OOM 稳定运行，又达成了 89.95% 召回率下的实时痛点洞察与 AI 决策生成。"
    )
    add_body(
        doc,
        "不足与展望：受限于课程实验周期，当前流式预警采用按真实时间戳倍速回放的文件流仿真；后续可进一步接入线上 Kafka 消息队列完成百万级评论下的多节点水平扩缩容压测，并引入游戏官方补丁正文的多语种大模型因果对齐，实现每次版本更新后玩家核心情绪反转的自动归因。"
    )

    doc.save(OUT_DOCX)
    print("Saved DOCX:", OUT_DOCX)


if __name__ == "__main__":
    main()
