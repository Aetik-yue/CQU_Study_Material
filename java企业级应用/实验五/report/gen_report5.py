# -*- coding: utf-8 -*-
"""基于实验报告模板生成《Java企业级应用》实验五实验报告。
沿用前序实验（实验一~实验四）验证过的排版流水线：
- 直接打开教师官方模板 docx，完整保留封面表格、页眉与一、二部分；
- 支持 **加粗** 内联标记、代码灰底块、动态源码抽取、带表题的蓝灰表头表格；
- 图与图注装入 cantSplit 1x1 无边框框架（防跨页图注分离与固定行距裁图）。
"""
import io
import os
import re
import sys
import tempfile

from docx import Document
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt
from PIL import Image

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

from report_content5 import CONTENT
from report_content5b import CONTENT_SI

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
BE = os.path.join(ROOT, 'news-crawler-backend')
SRC = os.path.join(BE, 'src', 'main', 'java', 'com', 'cqu', 'newspulse')
UI = os.path.join(ROOT, 'news-crawler-frontend', 'src')
FIG_D = os.path.join(BASE, 'figs', 'diagrams')
FIG_S = os.path.join(BASE, 'figs', 'screens')
TEMPLATE = os.path.join(ROOT, '学号姓名5-实验题目（实验报告模板）_-_2026秋版.docx')
OUT = os.path.join(ROOT, '5-20240395严浩睿-基于网络爬虫的新闻网站.docx')

EA_BODY = '宋体'
EA_HEAD = '黑体'
EA_KAI = '楷体'
ASCII_BODY = 'Times New Roman'
ASCII_CODE = 'Consolas'
LINE = Pt(19.5)
CODE_LINE = Pt(12.2)
CODE_SIZE = 8.5
MAX_TABLE_W = 14.0
MAX_FIG_PX = 3600

DIAGRAMS = {
    '01-func-org.png', '02-architecture.png', '03-deploy.png',
    '04-activity-crawler.png', '05-seq-crawl.png', '06-seq-read-analytics.png',
    '07-class-core.png', '08-er.png'
}

INLINE_RE = re.compile(r'\*\*(.+?)\*\*|`([^`]+?)`')


def set_run(run, size=12, ea=EA_BODY, ascii_=ASCII_BODY, bold=False, italic=False, color=None):
    run.font.name = ascii_
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.italic = italic
    if color is not None:
        run.font.color.rgb = color
    rPr = run._element.get_or_add_rPr()
    rFonts = rPr.find(qn('w:rFonts'))
    if rFonts is None:
        rFonts = OxmlElement('w:rFonts')
        rPr.insert(0, rFonts)
    rFonts.set(qn('w:eastAsia'), ea)
    return run


def add_rich_runs(p, text, size=12, ea=EA_BODY, ascii_=ASCII_BODY, bold=False):
    pos = 0
    matched = False
    for m in INLINE_RE.finditer(text):
        matched = True
        if m.start() > pos:
            set_run(p.add_run(text[pos:m.start()]), size=size, ea=ea, ascii_=ascii_, bold=bold)
        if m.group(1) is not None:
            add_rich_runs(p, m.group(1), size=size, ea=ea, ascii_=ascii_, bold=True)
        else:
            set_run(p.add_run(m.group(2)), size=max(size - 1, 9), ea=ea, ascii_=ASCII_CODE, bold=bold)
        pos = m.end()
    if not matched:
        set_run(p.add_run(text), size=size, ea=ea, ascii_=ascii_, bold=bold)
        return
    if pos < len(text):
        set_run(p.add_run(text[pos:]), size=size, ea=ea, ascii_=ascii_, bold=bold)


def base_para(container, text, size=12, indent=True, ea=EA_BODY, ascii_=ASCII_BODY,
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
    add_rich_runs(p, text, size=size, ea=ea, ascii_=ascii_, bold=bold)
    return p


def h1(container, text):
    return base_para(container, text, size=12, indent=False, ea=EA_HEAD,
                     bold=False, align=WD_ALIGN_PARAGRAPH.LEFT,
                     before=10, after=4, keep=True, line=Pt(21))


def h2(container, text):
    return base_para(container, text, size=12, indent=False, ea=EA_BODY,
                     bold=True, align=WD_ALIGN_PARAGRAPH.LEFT, before=10, after=4, keep=True)


def bullet(container, text):
    p = container.add_paragraph()
    pf = p.paragraph_format
    pf.line_spacing = LINE
    pf.space_before = Pt(0)
    pf.space_after = Pt(1)
    pf.left_indent = Pt(24)
    pf.first_line_indent = Pt(-12)
    set_run(p.add_run('• '))
    add_rich_runs(p, text)
    return p


def shade_para(p, fill):
    pPr = p._p.get_or_add_pPr()
    shd = OxmlElement('w:shd')
    shd.set(qn('w:val'), 'clear')
    shd.set(qn('w:fill'), fill)
    pPr.append(shd)


def add_code(container, code):
    lines = code.rstrip('\n').split('\n')
    for i, line in enumerate(lines):
        p = container.add_paragraph()
        p.alignment = WD_ALIGN_PARAGRAPH.LEFT
        pf = p.paragraph_format
        pf.line_spacing = CODE_LINE
        pf.space_before = Pt(5 if i == 0 else 0)
        pf.space_after = Pt(7 if i == len(lines) - 1 else 0)
        pf.keep_with_next = i < len(lines) - 1
        pf.left_indent = Pt(6)
        shade_para(p, 'F5F5F5')
        set_run(p.add_run(line if line.strip() else ' '),
                size=CODE_SIZE, ea=EA_BODY, ascii_=ASCII_CODE)


def set_table_borders(tbl):
    tblPr = tbl._tbl.tblPr
    borders = OxmlElement('w:tblBorders')
    for edge in ('top', 'left', 'bottom', 'right', 'insideH', 'insideV'):
        el = OxmlElement('w:' + edge)
        el.set(qn('w:val'), 'single')
        el.set(qn('w:sz'), '4')
        el.set(qn('w:color'), '9AA7B8')
        borders.append(el)
    tblPr.append(borders)


def shade_cell(cell, color):
    shd = OxmlElement('w:shd')
    shd.set(qn('w:val'), 'clear')
    shd.set(qn('w:fill'), color)
    cell._tc.get_or_add_tcPr().append(shd)


def add_table(container, header, rows, widths=None, cap=None):
    if cap:
        base_para(container, cap, size=10.5, indent=False, ea=EA_KAI,
                  align=WD_ALIGN_PARAGRAPH.CENTER, before=8, after=3, keep=True)
    ncol = len(header)
    if widths is None:
        widths = [MAX_TABLE_W / ncol] * ncol
    total = sum(widths)
    if total > MAX_TABLE_W:
        widths = [w * MAX_TABLE_W / total for w in widths]
    tbl = container.add_table(rows=1 + len(rows), cols=ncol)
    tbl.alignment = WD_TABLE_ALIGNMENT.CENTER
    set_table_borders(tbl)
    tbl.autofit = False
    for j, text in enumerate(header):
        cell = tbl.cell(0, j)
        shade_cell(cell, 'D9E2F3')
        p = cell.paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.line_spacing = Pt(15)
        set_run(p.add_run(text.strip()), size=10, bold=True)
    for i, row in enumerate(rows):
        for j, text in enumerate(row):
            cell = tbl.cell(i + 1, j)
            p = cell.paragraphs[0]
            p.alignment = WD_ALIGN_PARAGRAPH.LEFT
            p.paragraph_format.line_spacing = Pt(15)
            add_rich_runs(p, text.strip(), size=10)
    for j, w in enumerate(widths):
        for i in range(len(rows) + 1):
            tbl.cell(i, j).width = Cm(w)
    spacer = container.add_paragraph()
    spacer.paragraph_format.space_after = Pt(2)
    spacer.paragraph_format.line_spacing = Pt(6)
    return tbl


def add_figure(container, png, cap, width_cm):
    path = os.path.join(FIG_D if png in DIAGRAMS else FIG_S, png)
    MAX_FIG_H_CM = 18.8
    im = Image.open(path)
    if im.size[0] > MAX_FIG_PX:
        scale = MAX_FIG_PX / im.size[0]
        tmp = os.path.join(tempfile.gettempdir(), 'r5_' + png)
        im.resize((MAX_FIG_PX, int(im.size[1] * scale)), Image.LANCZOS).save(tmp)
        path = tmp
    w_px, h_px = Image.open(path).size
    est_h = width_cm * h_px / w_px
    if est_h > MAX_FIG_H_CM:
        width_cm = min(MAX_FIG_H_CM * w_px / h_px, 14.0)
    width_cm = min(width_cm, 14.0)

    frame = container.add_table(rows=1, cols=1)
    frame.alignment = WD_TABLE_ALIGNMENT.CENTER
    frame.autofit = False
    tr_pr = frame.rows[0]._tr.get_or_add_trPr()
    tr_pr.append(OxmlElement('w:cantSplit'))
    col_w = Cm(min(width_cm + 0.6, MAX_TABLE_W))
    frame.columns[0].width = col_w
    fcell = frame.cell(0, 0)
    fcell.width = col_w
    p = fcell.paragraphs[0]
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    pf = p.paragraph_format
    pf.space_before = Pt(6)
    pf.space_after = Pt(2)
    pf.line_spacing = 1.0
    pic_run = p.add_run()
    pic_run.add_picture(path, width=Cm(width_cm))
    pic_run.add_break(WD_BREAK.LINE)
    set_run(p.add_run(cap), size=10.5, ea=EA_KAI)

    tail = fcell.add_paragraph() if len(fcell.paragraphs) == 1 else fcell.paragraphs[-1]
    tail.paragraph_format.line_spacing = Pt(2)
    tail.paragraph_format.space_before = Pt(0)
    tail.paragraph_format.space_after = Pt(0)


def extract(path, start_marker, end_marker, extra=0):
    lines = io.open(path, encoding='utf-8-sig').read().split('\n')
    si = next(i for i, l in enumerate(lines) if start_marker in l)
    ei = next(i for i, l in enumerate(lines) if i >= si and end_marker in l)
    return '\n'.join(lines[si:ei + 1 + extra])


def code_from_source(key):
    j = lambda *parts: os.path.join(SRC, *parts)
    u = lambda *parts: os.path.join(UI, *parts)
    if key == 'yml-app':
        return io.open(os.path.join(BE, 'src', 'main', 'resources', 'application.yml'),
                       encoding='utf-8-sig').read()
    if key == 'tpl-crawl':
        return extract(j('crawler', 'AbstractNewsCrawlerTemplate.java'),
                       'public final CrawlTaskLog executeCrawlSource',
                       'return savedLog;', extra=1)
    if key == 'strategy-v2':
        return extract(j('crawler', 'strategy', 'CquNewsV2ParserStrategy.java'),
                       'public NewsArticle parseArticleDetail',
                       'return article;', extra=1)
    if key == 'factory':
        return extract(j('crawler', 'strategy', 'NewsParserFactory.java'),
                       'public class NewsParserFactory',
                       'return strategy;', extra=2)
    if key == 'ssrf':
        return extract(j('security', 'UrlSecurityValidator.java'),
                       'public void validateOrThrow',
                       'throw se;', extra=4)
    if key == 'xss':
        return extract(j('security', 'HtmlSanitizer.java'),
                       'private static final Safelist NEWS_SAFELIST',
                       'return Jsoup.clean(', extra=1)
    if key == 'interceptor':
        return extract(j('security', 'AdminTokenInterceptor.java'),
                       'public boolean preHandle',
                       'return true;', extra=1)
    if key == 'jpql':
        return extract(j('repository', 'NewsArticleRepository.java'),
                       '@Query("""',
                       'Pageable pageable', extra=1)
    if key == 'axios':
        return extract(u('api', 'index.js'),
                       'const http = axios.create',
                       'export const newsApi', extra=-2)
    raise KeyError(key)


def render(container, content):
    lines = content.split('\n')
    i = 0
    while i < len(lines):
        s = lines[i].strip()
        if not s:
            i += 1
            continue
        if s.startswith('[[TABLE'):
            block = []
            i += 1
            while lines[i].strip() != ']]':
                block.append(lines[i].strip())
                i += 1
            cap = None
            widths = None
            if block and block[0].startswith('T:'):
                cap = block.pop(0)[2:].strip()
            if block and block[0].startswith('w:'):
                widths = [float(x) for x in block.pop(0)[2:].split('|')]
            rows = [r.split('|') for r in block]
            add_table(container, rows[0], rows[1:], widths, cap)
        elif s == '[[CODE':
            block = []
            i += 1
            while lines[i].rstrip() != ']]':
                block.append(lines[i])
                i += 1
            add_code(container, '\n'.join(block))
        elif s.startswith('[[CODE:'):
            key = s[len('[[CODE:'):-2]
            add_code(container, code_from_source(key))
        elif s.startswith('[[FIG '):
            body = s[len('[[FIG '):-2]
            png, cap, width = body.split('|')
            add_figure(container, png.strip(), cap.strip(), float(width))
        elif s.startswith('## '):
            h2(container, s[3:])
        elif s.startswith('# '):
            h1(container, s[2:])
        elif s.startswith('- '):
            bullet(container, s[2:])
        else:
            base_para(container, s)
        i += 1


def add_page_number(section):
    footer = section.footer
    footer.is_linked_to_previous = False
    p = footer.paragraphs[0] if footer.paragraphs else footer.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = p.add_run()
    f1 = OxmlElement('w:fldChar'); f1.set(qn('w:fldCharType'), 'begin')
    it = OxmlElement('w:instrText'); it.set(qn('xml:space'), 'preserve'); it.text = 'PAGE'
    f2 = OxmlElement('w:fldChar'); f2.set(qn('w:fldCharType'), 'end')
    run._r.append(f1); run._r.append(it); run._r.append(f2)
    set_run(run, size=9)


def fill_cover(tbl):
    row = tbl.rows[0]
    vals = {2: '2024级 计算机科学与技术03班', 6: '严浩睿', 8: '20240395'}
    for idx, val in vals.items():
        cell = row.cells[idx]
        for p in list(cell.paragraphs)[1:]:
            p._element.getparent().remove(p._element)
        p = cell.paragraphs[0]
        for r in list(p.runs):
            r._element.getparent().remove(r._element)
        set_run(p.add_run(val), size=11, bold=True)


def main():
    doc = Document(TEMPLATE)

    # 删除模板末尾“实验报告填写说明”及其后所有空白占位段（保留最后1个极小段避免 Word 末段约束问题）
    kill = False
    tail_empty = []
    for p in list(doc.paragraphs):
        t = p.text.strip()
        if t.startswith('实验报告填写说明'):
            kill = True
        if kill:
            p._element.getparent().remove(p._element)
        elif not t and len(p.runs) == 0:
            tail_empty.append(p)
    # 压缩表格后残留空段，防止多出空白尾页
    for p in tail_empty[-4:]:
        p.paragraph_format.line_spacing = Pt(1)
        p.paragraph_format.space_before = Pt(0)
        p.paragraph_format.space_after = Pt(0)
        for r in p.runs:
            r.font.size = Pt(1)

    tbl = doc.tables[0]
    fill_cover(tbl)

    for r in (8, 9):
        trPr = tbl.rows[r]._tr.trPr
        if trPr is not None:
            for h in trPr.findall(qn('w:trHeight')):
                h.set(qn('w:hRule'), 'atLeast')

    cell3 = tbl.rows[8].cells[0]
    cell4 = tbl.rows[9].cells[0]

    for cell in (cell3, cell4):
        for p in list(cell.paragraphs)[1:]:
            p._element.getparent().remove(p._element)

    cell4.paragraphs[0].paragraph_format.page_break_before = True

    render(cell3, CONTENT)
    render(cell4, CONTENT_SI)

    for sec in doc.sections:
        add_page_number(sec)
        for hdr in (sec.header, sec.first_page_header, sec.even_page_header):
            for hp in hdr.paragraphs:
                if '实验报告' in hp.text and '4' in hp.text:
                    for hr in hp.runs:
                        if '4' in hr.text:
                            hr.text = hr.text.replace('4', '5')

    doc.save(OUT)
    print('已生成实验五报告:', OUT)
    print('第三部分段落数:', len(cell3.paragraphs), '第四部分段落数:', len(cell4.paragraphs))


if __name__ == '__main__':
    main()
