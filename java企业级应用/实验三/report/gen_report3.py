# -*- coding: utf-8 -*-
"""基于实验三模板生成《Java企业级应用》实验三实验报告。"""
import io
import os
import re
import sys
import unicodedata

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

from report_content3 import CONTENT, CONTENT_SI  # noqa: E402

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)                       # 实验三
WEB = os.path.join(ROOT, "webgrade")
SRC = os.path.join(WEB, "src", "main", "java", "com", "cqu", "webgrade")
FIG_D = os.path.join(WEB, "docs", "diagrams")
FIG_S = os.path.join(BASE, "figs", "screens")
TEMPLATE = os.path.join(ROOT, "学号姓名3-实验题目（实验报告模板）_-_2026秋版.docx")
OUT = os.path.join(ROOT, "20240395严浩睿3-基于RBAC的学生成绩管理系统.docx")

EA_BODY = "宋体"
EA_HEAD = "黑体"
EA_KAI = "楷体"
ASCII_BODY = "Times New Roman"
ASCII_CODE = "Consolas"
LINE = Pt(20)
CODE_LINE = Pt(12.5)
CODE_SIZE = 8.5
MAX_TABLE_W = 14.0

DIAGRAMS = {
    "01-func-org.png", "02-architecture.png", "03-class-model.png", "04-class-web.png",
    "05-er.png", "06-flow-request.png", "07-flow-login.png",
    "08-sequence-import.png", "09-sequence-publish.png",
}

# 包裹表开关（原子化图/表）；用于问题定位时二分
WRAP_FIG = True
WRAP_TBL = True


def set_run(run, size=12, ea=EA_BODY, ascii_=ASCII_BODY, bold=False, italic=False):
    run.font.name = ascii_
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.italic = italic
    run._element.rPr.rFonts.set(qn("w:eastAsia"), ea)
    return run


def para(container, text, size=12, indent=True, ea=EA_BODY, ascii_=ASCII_BODY,
         bold=False, align=None, before=0, after=0, keep=False, line=None, color=None):
    p = container.add_paragraph()
    pf = p.paragraph_format
    pf.line_spacing = line if line is not None else LINE
    pf.space_before = Pt(before)
    pf.space_after = Pt(after)
    pf.keep_with_next = keep
    if indent:
        pf.first_line_indent = Pt(size * 2)
    if align is not None:
        p.alignment = align
    run = set_run(p.add_run(text), size=size, ea=ea, ascii_=ascii_, bold=bold)
    if color:
        run.font.color.rgb = __import__("docx.shared", fromlist=["RGBColor"]).RGBColor.from_string(color)
    return p


def h1(container, text, page_break=False):
    p = para(container, text, size=14, indent=False, ea=EA_HEAD, bold=True,
             align=WD_ALIGN_PARAGRAPH.LEFT, before=6, after=8, keep=True, line=Pt(24))
    if page_break:
        p.paragraph_format.page_break_before = True
    return p


def h2(container, text):
    return para(container, text, size=12, indent=False, ea=EA_BODY, bold=True,
                align=WD_ALIGN_PARAGRAPH.LEFT, before=8, after=3, keep=True)


def bullet(container, text):
    p = container.add_paragraph()
    pf = p.paragraph_format
    pf.line_spacing = LINE
    pf.space_before = Pt(0)
    pf.space_after = Pt(0)
    pf.left_indent = Pt(24)
    pf.first_line_indent = Pt(-12)
    set_run(p.add_run("●" + text))
    return p


def caption(container, text):
    return para(container, text, size=10.5, indent=False, ea=EA_KAI,
                align=WD_ALIGN_PARAGRAPH.CENTER, before=2, after=8)


def shade_para(p, fill):
    pPr = p._p.get_or_add_pPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:fill"), fill)
    pPr.append(shd)


def display_len(text):
    return sum(2 if unicodedata.east_asian_width(c) in ("W", "F") else 1 for c in text)


def wrap_code_lines(code, max_width=70):
    wrapped = []
    for raw in code.split("\n"):
        line = raw.rstrip()
        if display_len(line) <= max_width:
            wrapped.append(line)
            continue
        rest = line
        while display_len(rest) > max_width:
            width = 0
            cut = 0
            for i, ch in enumerate(rest):
                w = 2 if unicodedata.east_asian_width(ch) in ("W", "F") else 1
                if width + w > max_width:
                    break
                width += w
                cut = i + 1
            space = rest.rfind(" ", 0, cut)
            if space >= 30:
                cut = space
            else:
                # 无合适空格时在 ( , = 等标点之后断行，避免标识符/字符串在行宽处内部截断
                for ch in "(,=+":
                    p = rest.rfind(ch, 30, cut)
                    if p != -1:
                        cut = p + 1
                        break
            wrapped.append(rest[:cut].rstrip())
            rest = "        " + rest[cut:].lstrip()
        wrapped.append(rest)
    return wrapped


def add_code(container, code):
    lines = wrap_code_lines(code)
    for i, line in enumerate(lines):
        p = container.add_paragraph()
        p.alignment = WD_ALIGN_PARAGRAPH.LEFT
        pf = p.paragraph_format
        pf.line_spacing = CODE_LINE
        pf.space_before = Pt(4 if i == 0 else 0)
        pf.space_after = Pt(6 if i == len(lines) - 1 else 0)
        pf.keep_with_next = i < len(lines) - 1
        pf.left_indent = Pt(6)
        shade_para(p, "F5F5F5")
        leading = len(line) - len(line.lstrip(" "))
        if leading:
            line = "\u00A0" * leading + line[leading:]
        run = set_run(p.add_run(line if line.strip() else " "), size=CODE_SIZE,
                      ea=EA_BODY, ascii_=ASCII_CODE)
        for t in run._r.findall(qn("w:t")):
            t.set(qn("xml:space"), "preserve")


TBLPR_ORDER = ["tblStyle", "tblpPr", "tblOverlap", "bidiVisual", "tblStyleRowBandSize",
               "tblStyleColBandSize", "tblW", "jc", "tblCellSpacing", "tblInd",
               "tblBorders", "shd", "tblLayout", "tblCellMar", "tblLook",
               "tblCaption", "tblDescription"]


def tblpr_insert(tblPr, el):
    """按 OOXML schema 顺序把 tblBorders/tblCellMar 插入 tblPr
    （如 tblCellMar 必须位于 tblLayout 之后、tblLook 之前）。"""
    tag = el.tag.split("}")[-1]
    idx = TBLPR_ORDER.index(tag) if tag in TBLPR_ORDER else 99
    for child in tblPr:
        ctag = child.tag.split("}")[-1]
        cidx = TBLPR_ORDER.index(ctag) if ctag in TBLPR_ORDER else 99
        if cidx > idx:
            child.addprevious(el)
            return
    tblPr.append(el)


def set_table_borders(tbl):
    tblPr = tbl._tbl.tblPr
    borders = OxmlElement("w:tblBorders")
    for edge in ("top", "left", "bottom", "right", "insideH", "insideV"):
        el = OxmlElement("w:" + edge)
        el.set(qn("w:val"), "single")
        el.set(qn("w:sz"), "4")
        el.set(qn("w:color"), "9AA7B8")
        borders.append(el)
    tblpr_insert(tblPr, borders)


def set_table_borders_none(tbl):
    tblPr = tbl._tbl.tblPr
    borders = OxmlElement("w:tblBorders")
    for edge in ("top", "left", "bottom", "right", "insideH", "insideV"):
        el = OxmlElement("w:" + edge)
        el.set(qn("w:val"), "none")
        el.set(qn("w:sz"), "0")
        borders.append(el)
    tblpr_insert(tblPr, borders)


def set_table_cell_margins_zero(tbl):
    tblPr = tbl._tbl.tblPr
    mar = OxmlElement("w:tblCellMar")
    for edge in ("top", "left", "bottom", "right"):
        el = OxmlElement("w:" + edge)
        el.set(qn("w:w"), "0")
        el.set(qn("w:type"), "dxa")
        mar.append(el)
    tblpr_insert(tblPr, mar)


def minimize_para(p):
    """把空段落压到最小高度（包裹表尾必需段落用）。"""
    pPr = p._p.get_or_add_pPr()
    pPr_rPr = pPr.find(qn("w:rPr"))
    if pPr_rPr is None:
        pPr_rPr = OxmlElement("w:rPr")
        pPr.append(pPr_rPr)
    sz = OxmlElement("w:sz"); sz.set(qn("w:val"), "2"); pPr_rPr.append(sz)
    szCs = OxmlElement("w:szCs"); szCs.set(qn("w:val"), "2"); pPr_rPr.append(szCs)
    pf = p.paragraph_format
    pf.line_spacing = Pt(2)
    pf.space_before = Pt(0)
    pf.space_after = Pt(0)


def shade_cell(cell, color):
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:fill"), color)
    cell._tc.get_or_add_tcPr().append(shd)


def set_row_props(row, header=False):
    """行内容不跨页断行（cantSplit）；表头行在各页顶端重复（tblHeader）。"""
    trPr = row._tr.get_or_add_trPr()
    cant = OxmlElement("w:cantSplit")
    trPr.append(cant)
    if header:
        trPr.append(OxmlElement("w:tblHeader"))


def add_table(container, header, rows, widths=None, cap=None, keep_together=False):
    host = container
    wrapper = None
    if keep_together and WRAP_TBL:
        # 整表不跨页：套一层无边框 1×1 表，行设 cantSplit（行放不下时整体移下页，
        # 比 keepNext 链可靠——Word 对过长 keepNext 链会在页内贪婪填充后断链）。
        wrapper = container.add_table(rows=1, cols=1)
        wrapper.autofit = False
        set_table_borders_none(wrapper)
        set_table_cell_margins_zero(wrapper)
        wcell = wrapper.cell(0, 0)
        wcell.width = Cm(MAX_TABLE_W + 0.5)
        wrapper.columns[0].width = Cm(MAX_TABLE_W + 0.5)
        set_row_props(wrapper.rows[0])
        minimize_para(wcell.paragraphs[0])  # 压掉单元格自带的空段
        host = wcell
    if cap:
        para(host, cap, size=10.5, indent=False, ea=EA_KAI,
             align=WD_ALIGN_PARAGRAPH.CENTER, before=8, after=3, keep=True)
    ncol = len(header)
    if widths is None:
        widths = [MAX_TABLE_W / ncol] * ncol
    total = sum(widths)
    if total > MAX_TABLE_W:
        widths = [w * MAX_TABLE_W / total for w in widths]
    tbl = host.add_table(rows=1 + len(rows), cols=ncol)
    try:
        tbl.style = "Table Grid"
    except KeyError:
        pass
    set_table_borders(tbl)
    tbl.autofit = False
    for i in range(len(rows) + 1):
        set_row_props(tbl.rows[i], header=(i == 0))
    # 嵌套表无法依赖 tblHeader 重复表头（Word 对嵌套表不生效），
    # 改用段落 keepNext 保证：表头行始终与首个数据行同页。
    for cell in tbl.rows[0].cells:
        for p in cell.paragraphs:
            p.paragraph_format.keep_with_next = True
    for j, text in enumerate(header):
        cell = tbl.cell(0, j)
        shade_cell(cell, "D9E2F3")
        p = cell.paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.line_spacing = Pt(14)
        set_run(p.add_run(text), size=10, bold=True)
    for i, row in enumerate(rows):
        for j, text in enumerate(row):
            cell = tbl.cell(i + 1, j)
            p = cell.paragraphs[0]
            p.alignment = WD_ALIGN_PARAGRAPH.LEFT
            p.paragraph_format.line_spacing = Pt(14)
            set_run(p.add_run(text), size=10)
    for j, w in enumerate(widths):
        for i in range(len(rows) + 1):
            tbl.cell(i, j).width = Cm(w)
    if wrapper is not None:
        # 单元格内表格后必须有段落，压到最小高度
        tail_ps = host.paragraphs
        if tail_ps and not tail_ps[-1].text.strip():
            minimize_para(tail_ps[-1])
        else:
            minimize_para(host.add_paragraph())
    spacer = container.add_paragraph()
    spacer.paragraph_format.space_after = Pt(2)
    spacer.paragraph_format.line_spacing = Pt(6)
    return tbl


def add_figure(container, png, cap, width_cm):
    if png in DIAGRAMS:
        folder = FIG_D
    else:
        folder = FIG_S
    path = os.path.join(folder, png)
    if not os.path.exists(path):
        raise FileNotFoundError(path)
    host = container
    if WRAP_FIG:
        # 图+图注装进无边框 1×1 cantSplit 包裹表：二者原子化，永不跨页分离
        # （本 Word 版本对嵌套单元格中的 keepNext 在临界处不生效，cantSplit 行整体迁移才可靠）
        wrapper = container.add_table(rows=1, cols=1)
        wrapper.autofit = False
        set_table_borders_none(wrapper)
        set_table_cell_margins_zero(wrapper)
        wcell = wrapper.cell(0, 0)
        wcell.width = Cm(MAX_TABLE_W + 0.5)
        wrapper.columns[0].width = Cm(MAX_TABLE_W + 0.5)
        set_row_props(wrapper.rows[0])
        minimize_para(wcell.paragraphs[0])  # 压掉单元格自带的空段
        host = wcell
        end_cell = wcell
    p = host.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    pf = p.paragraph_format
    pf.space_before = Pt(6)
    pf.space_after = Pt(2)
    pf.keep_with_next = True
    p.add_run().add_picture(path, width=Cm(min(width_cm, MAX_TABLE_W)))
    caption(host, cap)
    if WRAP_FIG:
        tail = end_cell.paragraphs
        if tail and not tail[-1].text.strip():
            minimize_para(tail[-1])
        else:
            minimize_para(end_cell.add_paragraph())
    spacer = container.add_paragraph()
    spacer.paragraph_format.space_after = Pt(2)
    spacer.paragraph_format.line_spacing = Pt(6)


def extract(path, start_marker, end_marker, extra=0):
    lines = io.open(path, encoding="utf-8-sig").read().split("\n")
    si = next(i for i, line in enumerate(lines) if start_marker in line)
    ei = next(i for i, line in enumerate(lines) if i >= si and end_marker in line)
    return "\n".join(lines[si:ei + 1 + extra])


def code_from_source(key):
    if key == "baseservlet":
        return extract(os.path.join(SRC, "servlet", "BaseServlet.java"),
                       "private void handle", "protected abstract void dispatch", extra=1)
    if key == "permfilter":
        return extract(os.path.join(SRC, "filter", "PermissionFilter.java"),
                       "String[] codes = UrlPermissionMap.resolve", "private void deny", extra=0)
    if key == "publish":
        return extract(os.path.join(SRC, "service", "ScoreService.java"),
                       "public int publish", "private static BigDecimal weight", extra=0)
    if key == "tx":
        return extract(os.path.join(SRC, "jdbc", "JdbcTemplate.java"),
                       "public void tx", "// ===== 内部", extra=0)
    if key == "proxy":
        return extract(os.path.join(SRC, "service", "ServiceProxyFactory.java"),
                       "public Object invoke", "private boolean isWrite", extra=0)
    if key == "csv":
        return extract(os.path.join(SRC, "task", "CsvImportTask.java"),
                       "public void run", "private static BigDecimal parse", extra=0)
    if key == "datascope":
        return extract(os.path.join(SRC, "service", "ScoreService.java"),
                       "private void checkTeacherScope", "public List<Score> myScores", extra=0)
    if key == "slowsql":
        return extract(os.path.join(SRC, "jdbc", "JdbcTemplate.java"),
                       "private <R> R execute(String sql, Object[] args, SqlAction action, int keyMode)",
                       "private void bind", extra=0)
    if key == "remember":
        return extract(os.path.join(SRC, "security", "RememberMeService.java"),
                       "public VerifyResult verify", "public void revoke", extra=0)
    raise KeyError(key)


def render(container, content):
    lines = content.split("\n")
    n = len(lines)

    def next_nonblank(idx):
        j = idx + 1
        while j < n and not lines[j].strip():
            j += 1
        return lines[j].strip() if j < n else ""

    # 图前段落与图绑定（keepNext），避免标题/引文段落与插图被分页拆开
    next_is_fig = [next_nonblank(i).startswith("[[FIG") for i in range(n)]
    i = 0
    while i < len(lines):
        s = lines[i].strip()
        if not s:
            i += 1
            continue
        if s.startswith("[[TABLE"):
            block = []
            i += 1
            while lines[i].strip() != "]]":
                block.append(lines[i].strip())
                i += 1
            cap = None
            widths = None
            keep_together = False
            if block and block[0].startswith("T:"):
                cap = block.pop(0)[2:].strip()
            if block and block[0].startswith("w:"):
                widths = [float(x) for x in block.pop(0)[2:].split("|")]
            if block and block[0] == "K:":
                block.pop(0)
                keep_together = True
            rows = [r.split("|") for r in block]
            add_table(container, rows[0], rows[1:], widths, cap, keep_together)
        elif s.startswith("[[CODE:"):
            key = s[len("[[CODE:"):-2]
            add_code(container, code_from_source(key))
        elif s.startswith("[[FIG "):
            body = s[len("[[FIG "):-2]
            png, cap, width = body.split("|")
            add_figure(container, png, cap, float(width))
        elif s.startswith("## "):
            h2(container, s[3:])
        elif s.startswith("# "):
            h1(container, s[2:])
        elif s.startswith("- "):
            bullet(container, s[2:])
        else:
            para(container, s, keep=next_is_fig[i])
        i += 1


def add_page_number(section):
    footer = section.footer
    footer.is_linked_to_previous = False
    p = footer.paragraphs[0] if footer.paragraphs else footer.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = p.add_run()
    f1 = OxmlElement("w:fldChar"); f1.set(qn("w:fldCharType"), "begin")
    it = OxmlElement("w:instrText"); it.set(qn("xml:space"), "preserve"); it.text = "PAGE"
    f2 = OxmlElement("w:fldChar"); f2.set(qn("w:fldCharType"), "end")
    run._r.append(f1); run._r.append(it); run._r.append(f2)
    set_run(run, size=9)


def unbind_row_start(cell, n=6):
    """解绑单元格开头若干段的 keepNext 链，避免 Word 把整块内容推到新页。"""
    for p in list(cell._tc.iter(qn("w:p")))[:n]:
        pPr = p.find(qn("w:pPr"))
        if pPr is not None:
            kn = pPr.find(qn("w:keepNext"))
            if kn is not None:
                pPr.remove(kn)


def trim_trailing_empty(container):
    """删除单元格末尾的空段落（防止多出一页空白）。
    注意：单元格不能以表格结尾（OOXML 要求 tc 以段落收尾），
    因此若末尾空段的直接前驱是表格，必须保留该空段。"""
    ps = container.paragraphs
    while ps:
        last = ps[-1]
        prev = last._element.getprevious()
        if prev is not None and prev.tag == qn("w:tbl"):
            break  # 表格后的空段必须保留
        if last.text.strip() == "" and not last._element.findall(
                ".//" + qn("w:drawing")):
            last._element.getparent().remove(last._element)
            ps = container.paragraphs
        else:
            break


def main():
    doc = Document(TEMPLATE)

    # 删除模板末尾的填写说明段落
    for p in list(doc.paragraphs):
        text = p.text.strip()
        if text.startswith("实验报告填写说明") or text.startswith("1、第一、二部分") \
                or text.startswith("2、报告规范") or text.startswith("3、注意报告"):
            p._element.getparent().remove(p._element)

    tbl = doc.tables[0]
    # 封面信息：班级/姓名/学号
    tbl.cell(0, 2).text = "2024级  计科03 班"
    tbl.cell(0, 6).text = "严浩睿"
    tbl.cell(0, 8).text = "20240395"

    # 第三/四部分写入对应单元格（row8 / row9）
    cell3 = tbl.rows[8].cells[0]
    cell4 = tbl.rows[9].cells[0]
    for cell in (cell3, cell4):
        for p in list(cell.paragraphs):
            p._element.getparent().remove(p._element)

    h1(cell3, "三、实验过程或算法")
    render(cell3, CONTENT)
    unbind_row_start(cell3)
    trim_trailing_empty(cell3)
    h1(cell4, "四、实验结果及分析和（或）源程序调试过程、实验总结与体会")
    render(cell4, CONTENT_SI)
    unbind_row_start(cell4)
    trim_trailing_empty(cell4)

    for sec in doc.sections:
        add_page_number(sec)

    # 表格后的文档级空段落全部压到 1pt（Word 要求表后必有段落；4 个默认空段会多出一页空白）
    tail_ps = [p for p in doc.paragraphs if not p.text.strip()
               and not p._element.findall(".//" + qn("w:drawing"))]
    for tail in tail_ps:
        pPr = tail._p.get_or_add_pPr()
        pPr_rPr = pPr.find(qn("w:rPr"))
        if pPr_rPr is None:
            pPr_rPr = OxmlElement("w:rPr")
            pPr.append(pPr_rPr)
        sz = OxmlElement("w:sz"); sz.set(qn("w:val"), "2"); pPr_rPr.append(sz)
        szCs = OxmlElement("w:szCs"); szCs.set(qn("w:val"), "2"); pPr_rPr.append(szCs)
        pf = tail.paragraph_format
        pf.line_spacing = Pt(2)
        pf.space_before = Pt(0)
        pf.space_after = Pt(0)
    if tail_ps:
        print(f"tail paragraphs minimized: {len(tail_ps)}")

    doc.save(OUT)
    print("已生成:", OUT)
    print("三部分段落数:", len(cell3.paragraphs), "四部分段落数:", len(cell4.paragraphs),
          "表格数:", len(doc.tables))


if __name__ == "__main__":
    main()
