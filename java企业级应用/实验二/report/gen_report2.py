# -*- coding: utf-8 -*-
"""基于实验二模板生成《Java企业级应用》实验二实验报告。"""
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

from report_content2 import CONTENT, CONTENT_SI  # noqa: E402

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)                       # 实验二
RBAC = os.path.join(ROOT, "rbac-cli")
SRC = os.path.join(RBAC, "src", "main", "java", "com", "cqu", "rbac")
RES = os.path.join(RBAC, "src", "main", "resources")
FIG_D = os.path.join(RBAC, "docs", "diagrams")
FIG_S = os.path.join(BASE, "figs", "screens")
FIG_L = os.path.join(BASE, "figs", "live")
FIG_C = os.path.join(BASE, "figs", "charts")
TEMPLATE = os.path.join(ROOT, "实验报告2模版.docx")
OUT = os.path.join(ROOT, "20240395严浩睿2-基于命令行的权限管理系统.docx")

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
    "01a-func-org-core.png", "01b-func-org-business.png", "02-architecture.png",
    "03-class-model.png", "04-class-core.png", "05-er.png", "06-flow-main.png",
    "07-sequence-protected.png", "08-sequence-async.png",
}


def set_run(run, size=12, ea=EA_BODY, ascii_=ASCII_BODY, bold=False, italic=False):
    run.font.name = ascii_
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.italic = italic
    run._element.rPr.rFonts.set(qn("w:eastAsia"), ea)
    return run


def para(container, text, size=12, indent=True, ea=EA_BODY, ascii_=ASCII_BODY,
         bold=False, align=None, before=0, after=0, keep=False, line=None):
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
    set_run(p.add_run(text), size=size, ea=ea, ascii_=ascii_, bold=bold)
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
    set_run(p.add_run("● " + text))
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
    """按显示宽度折行（中文占 2 列），避免长行冲出灰底代码块。"""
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
        # Word 会吞掉段首普通空格：用不换行空格保留代码缩进
        leading = len(line) - len(line.lstrip(" "))
        if leading:
            line = "\u00A0" * leading + line[leading:]
        run = set_run(p.add_run(line if line.strip() else " "), size=CODE_SIZE,
                      ea=EA_BODY, ascii_=ASCII_CODE)
        for t in run._r.findall(qn("w:t")):
            t.set(qn("xml:space"), "preserve")


def set_table_borders(tbl):
    tblPr = tbl._tbl.tblPr
    borders = OxmlElement("w:tblBorders")
    for edge in ("top", "left", "bottom", "right", "insideH", "insideV"):
        el = OxmlElement("w:" + edge)
        el.set(qn("w:val"), "single")
        el.set(qn("w:sz"), "4")
        el.set(qn("w:color"), "9AA7B8")
        borders.append(el)
    tblPr.append(borders)


def shade_cell(cell, color):
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:fill"), color)
    cell._tc.get_or_add_tcPr().append(shd)


def add_table(container, header, rows, widths=None, cap=None):
    if cap:
        para(container, cap, size=10.5, indent=False, ea=EA_KAI,
             align=WD_ALIGN_PARAGRAPH.CENTER, before=8, after=3, keep=True)
    ncol = len(header)
    if widths is None:
        widths = [MAX_TABLE_W / ncol] * ncol
    total = sum(widths)
    if total > MAX_TABLE_W:
        widths = [w * MAX_TABLE_W / total for w in widths]
    tbl = container.add_table(rows=1 + len(rows), cols=ncol)
    try:
        tbl.style = "Table Grid"
    except KeyError:
        pass
    set_table_borders(tbl)
    tbl.autofit = False
    for j, text in enumerate(header):
        cell = tbl.cell(0, j)
        shade_cell(cell, "D9E2F3")
        p = cell.paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.line_spacing = Pt(15)
        set_run(p.add_run(text), size=10, bold=True)
    for i, row in enumerate(rows):
        for j, text in enumerate(row):
            cell = tbl.cell(i + 1, j)
            p = cell.paragraphs[0]
            p.alignment = WD_ALIGN_PARAGRAPH.LEFT
            p.paragraph_format.line_spacing = Pt(15)
            set_run(p.add_run(text), size=10)
    for j, w in enumerate(widths):
        for i in range(len(rows) + 1):
            tbl.cell(i, j).width = Cm(w)
    spacer = container.add_paragraph()
    spacer.paragraph_format.space_after = Pt(2)
    spacer.paragraph_format.line_spacing = Pt(6)
    return tbl


def add_figure(container, png, cap, width_cm):
    if png in DIAGRAMS:
        folder = FIG_D
    elif os.path.exists(os.path.join(FIG_S, png)):
        folder = FIG_S
    elif os.path.exists(os.path.join(FIG_C, png)):
        folder = FIG_C
    else:
        folder = FIG_L
    path = os.path.join(folder, png)
    if not os.path.exists(path):
        raise FileNotFoundError(path)
    p = container.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    pf = p.paragraph_format
    pf.space_before = Pt(6)
    pf.space_after = Pt(2)
    pf.keep_with_next = True
    p.add_run().add_picture(path, width=Cm(min(width_cm, MAX_TABLE_W)))
    caption(container, cap)


def extract(path, start_marker, end_marker, extra=0):
    lines = io.open(path, encoding="utf-8-sig").read().split("\n")
    si = next(i for i, line in enumerate(lines) if start_marker in line)
    ei = next(i for i, line in enumerate(lines) if i >= si and end_marker in line)
    return "\n".join(lines[si:ei + 1 + extra])


def code_from_source(key):
    if key == "proxy":
        return extract(os.path.join(SRC, "proxy", "AuditAndAuthInvocationHandler.java"),
                       "public Object invoke", "throw cause;", extra=2)
    if key == "facade":
        return extract(os.path.join(SRC, "support", "AuthorizationFacade.java"),
                       "public Set<String> loadPermissions", "return codes;", extra=1)
    if key == "async":
        return extract(os.path.join(SRC, "task", "AsyncTaskEngine.java"),
                       "private void execute", "running.remove(task.getId());", extra=2)
    if key == "datascope":
        return extract(os.path.join(SRC, "service", "impl", "BizTaskServiceImpl.java"),
                       "private void checkCanView", "只能查看本人提交的任务", extra=1)
    if key == "sql":
        return extract(os.path.join(RES, "schema.sql"),
                       "CREATE TABLE IF NOT EXISTS sys_biz_task", "COMMENT ='业务任务表", extra=1)
    if key == "log":
        log_path = os.path.join(RBAC, "logs", "rbac.log")
        entries = []
        pattern = re.compile(
            r"^(\S+ \S+) INFO\s+\[(biz-worker-\d+)\].*?任务 (\S+) "
            r"(进度 \d+%（执行中）|执行成功，耗时 \d+ms)")
        if os.path.exists(log_path):
            with io.open(log_path, encoding="utf-8", errors="replace") as f:
                for line in f:
                    m = pattern.search(line)
                    if m:
                        entries.append((m.group(3), m.group(1).split(" ")[-1], m.group(2), m.group(4)))
        if entries:
            last_task = entries[-1][0]
            selected = [e for e in entries if e[0] == last_task][-6:]
            return "\n".join(f"{e[1]} [{e[2]}] {e[3]}" for e in selected)
        return "（运行日志中暂无 biz-worker 记录）"
    raise KeyError(key)


def render(container, content):
    lines = content.split("\n")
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
            if block and block[0].startswith("T:"):
                cap = block.pop(0)[2:].strip()
            if block and block[0].startswith("w:"):
                widths = [float(x) for x in block.pop(0)[2:].split("|")]
            rows = [r.split("|") for r in block]
            add_table(container, rows[0], rows[1:], widths, cap)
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
            para(container, s)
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
    """Word 对表格行首的 keep_with_next 链处理激进，会把整行推到新页（第三部分
    标题链曾导致前一页近 90% 留白）。解开开头 n 段的 keepNext，让内容自然续排。"""
    for p in list(cell._tc.iter(qn("w:p")))[:n]:
        pPr = p.find(qn("w:pPr"))
        if pPr is not None:
            kn = pPr.find(qn("w:keepNext"))
            if kn is not None:
                pPr.remove(kn)


def main():
    doc = Document(TEMPLATE)

    # 删除模板末尾的填写说明
    for p in list(doc.paragraphs):
        text = p.text.strip()
        if text.startswith("实验报告填写说明") or text.startswith("1、第一、二部分") \
                or text.startswith("2、报告规范") or text.startswith("3.、注意报告"):
            p._element.getparent().remove(p._element)

    tbl = doc.tables[0]
    # 封面信息：姓名/学号；班级按模板保留待填
    tbl.cell(0, 2).text = "2024级   计科03 班"
    tbl.cell(0, 6).text = "严浩睿"
    tbl.cell(0, 8).text = "20240395"

    # 放宽三/四两行的行高约束
    for r in (6, 7):
        trPr = tbl.rows[r]._tr.trPr
        if trPr is not None:
            for h in trPr.findall(qn("w:trHeight")):
                h.set(qn("w:hRule"), "atLeast")

    cell3 = tbl.rows[6].cells[0]
    cell4 = tbl.rows[7].cells[0]
    for cell in (cell3, cell4):
        for p in list(cell.paragraphs):
            p._element.getparent().remove(p._element)

    h1(cell3, "三、实验过程或算法")
    render(cell3, CONTENT)
    unbind_row_start(cell3)
    h1(cell4, "四、实验结果及分析和（或）源程序调试过程、实验总结与体会", page_break=True)
    render(cell4, CONTENT_SI)

    for sec in doc.sections:
        add_page_number(sec)

    doc.save(OUT)
    print("已生成:", OUT)
    print("三部分段落数:", len(cell3.paragraphs), "四部分段落数:", len(cell4.paragraphs),
          "表格数:", len(doc.tables))


if __name__ == "__main__":
    main()
