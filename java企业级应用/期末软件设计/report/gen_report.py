# -*- coding: utf-8 -*-
"""基于官方模板生成《Java 企业级应用》期末软件设计实验报告（GradeCloud）。"""
import io
import os
import re
import sys
import textwrap

from docx import Document
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

from report_content import SEC1, SEC2, SEC3_A, SEC3_B, SEC4, SEC5

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
BE = os.path.join(ROOT, 'gradecloud')
UI = os.path.join(ROOT, 'gradecloud-ui', 'src')
FIG_D = os.path.join(BASE, 'figs', 'diagrams')
FIG_S = os.path.join(BASE, 'figs', 'screens')
DIAGRAMS_DIR = os.path.join(BASE, 'diagrams')
TEMPLATE = os.path.join(ROOT, 'template_converted.docx')
OUT = os.path.join(ROOT, '20240395严浩睿-期末-基于SpringCloud微服务架构的学生成绩管理系统.docx')

EA_BODY = '宋体'
EA_HEAD = '黑体'
EA_KAI = '楷体'
ASCII_BODY = 'Times New Roman'
ASCII_CODE = 'Consolas'
CODE_LINE = Pt(12.5)
CODE_SIZE = 8.5
MAX_TABLE_W = 14.0
MAX_FIG_PX = 3600

DIAGRAMS = {
    '01-func-org.png', '02-architecture.png', '03-deploy.png',
    '04-seq-auth-trace.png', '05-seq-outbox.png', '06-flow-circuit.png',
    '07-pkg-maven.png', '08-class-core.png', '09-er-three-db.png'
}

RICH_RE = re.compile(r'\*\*((?:`[^`]+`|[^*]|\*(?!\*))+)\*\*|`([^`]+)`')


def _emit_plain_and_code(p, text, size, ea, ascii_, bold):
    pos = 0
    for m in re.finditer(r'`([^`]+)`', text):
        if m.start() > pos:
            set_run(p.add_run(text[pos:m.start()]), size=size, ea=ea, ascii_=ascii_, bold=bold)
        set_run(p.add_run(m.group(1)), size=size, ea=ea, ascii_=ascii_, bold=bold)
        pos = m.end()
    if pos < len(text):
        set_run(p.add_run(text[pos:]), size=size, ea=ea, ascii_=ascii_, bold=bold)


def set_run(run, size=12, ea=EA_BODY, ascii_=ASCII_BODY, bold=False, italic=False):
    run.font.name = ascii_
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.italic = italic
    rPr = run._element.get_or_add_rPr()
    rFonts = rPr.find(qn('w:rFonts'))
    if rFonts is None:
        rFonts = OxmlElement('w:rFonts')
        rPr.insert(0, rFonts)
    rFonts.set(qn('w:eastAsia'), ea)
    rFonts.set(qn('w:ascii'), ascii_)
    rFonts.set(qn('w:hAnsi'), ascii_)
    return run


def add_rich_runs(p, text, size=12, ea=EA_BODY, ascii_=ASCII_BODY, bold=False):
    pos = 0
    matched = False
    for m in RICH_RE.finditer(text):
        matched = True
        if m.start() > pos:
            set_run(p.add_run(text[pos:m.start()]), size=size, ea=ea, ascii_=ascii_, bold=bold)
        if m.group(1) is not None:
            _emit_plain_and_code(p, m.group(1), size=size, ea=ea, ascii_=ascii_, bold=True)
        else:
            set_run(p.add_run(m.group(2)), size=size, ea=ea, ascii_=ascii_, bold=bold)
        pos = m.end()
    if not matched:
        set_run(p.add_run(text), size=size, ea=ea, ascii_=ascii_, bold=bold)
        return
    if pos < len(text):
        set_run(p.add_run(text[pos:]), size=size, ea=ea, ascii_=ascii_, bold=bold)


def base_para(container, text, size=12, indent=True, ea=EA_BODY, ascii_=ASCII_BODY,
              bold=False, align=None, before=0, after=0, keep=False, line=1.5):
    p = container.add_paragraph()
    pf = p.paragraph_format
    pf.line_spacing = line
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
                     before=10, after=4, keep=True, line=1.5)


def h2(container, text):
    return base_para(container, text, size=12, indent=False, ea=EA_BODY,
                     bold=True, align=WD_ALIGN_PARAGRAPH.LEFT,
                     before=6, after=3, keep=True, line=1.5)


def bullet(container, text, sub=False):
    p = container.add_paragraph()
    pf = p.paragraph_format
    pf.line_spacing = 1.5
    pf.space_before = Pt(0)
    pf.space_after = Pt(0)
    pf.left_indent = Pt(36 if sub else 24)
    pf.first_line_indent = Pt(-12)
    set_run(p.add_run('◦ ' if sub else '• '))
    add_rich_runs(p, text)
    return p


def shade_para(p, fill):
    pPr = p._p.get_or_add_pPr()
    shd = OxmlElement('w:shd')
    shd.set(qn('w:val'), 'clear')
    shd.set(qn('w:fill'), fill)
    pPr.append(shd)


def add_code(container, code):
    lines = code.split('\n')
    for i, line in enumerate(lines):
        p = container.add_paragraph()
        p.alignment = WD_ALIGN_PARAGRAPH.LEFT
        pf = p.paragraph_format
        pf.line_spacing = CODE_LINE
        pf.space_before = Pt(4 if i == 0 else 0)
        pf.space_after = Pt(6 if i == len(lines) - 1 else 0)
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
                  align=WD_ALIGN_PARAGRAPH.CENTER, before=8, after=3, keep=True, line=1.2)
    ncol = len(header)
    if widths is None:
        widths = [MAX_TABLE_W / ncol] * ncol
    total = sum(widths)
    if total > MAX_TABLE_W:
        widths = [w * MAX_TABLE_W / total for w in widths]
    tbl = container.add_table(rows=1 + len(rows), cols=ncol)
    tbl.alignment = WD_TABLE_ALIGNMENT.CENTER
    try:
        tbl.style = 'Table Grid'
    except KeyError:
        pass
    set_table_borders(tbl)
    tbl.autofit = False
    for j, text in enumerate(header):
        cell = tbl.cell(0, j)
        shade_cell(cell, 'D9E2F3')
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
            add_rich_runs(p, text, size=10)
    for j, w in enumerate(widths):
        for i in range(len(rows) + 1):
            tbl.cell(i, j).width = Cm(w)
    spacer = container.add_paragraph()
    spacer.paragraph_format.space_after = Pt(2)
    spacer.paragraph_format.line_spacing = Pt(6)
    return tbl


def add_figure(container, png, cap, width_cm):
    if png in DIAGRAMS:
        path = os.path.join(DIAGRAMS_DIR, png)
        if not os.path.exists(path):
            path = os.path.join(FIG_D, png)
    else:
        path = os.path.join(FIG_S, png)
    MAX_FIG_H_CM = 18.5
    try:
        from PIL import Image
        im = Image.open(path)
        if im.size[0] > MAX_FIG_PX:
            import tempfile
            scale = MAX_FIG_PX / im.size[0]
            tmp = os.path.join(tempfile.gettempdir(), 'gc_' + png)
            im.resize((MAX_FIG_PX, int(im.size[1] * scale))).save(tmp)
            path = tmp
        w_px, h_px = Image.open(path).size
        est_h = width_cm * h_px / w_px
        if est_h > MAX_FIG_H_CM:
            width_cm = min(MAX_FIG_H_CM * w_px / h_px, 14.0)
    except Exception as e:
        print('[warn] figure sizing skipped:', png, e)
    frame = container.add_table(rows=1, cols=1)
    frame.alignment = WD_TABLE_ALIGNMENT.CENTER
    frame.autofit = False
    tr_pr = frame.rows[0]._tr.get_or_add_trPr()
    tr_pr.append(OxmlElement('w:cantSplit'))
    frame.columns[0].width = Cm(min(width_cm + 0.8, MAX_TABLE_W))
    fcell = frame.cell(0, 0)
    fcell.width = Cm(min(width_cm + 0.8, MAX_TABLE_W))
    p = fcell.paragraphs[0]
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    pf = p.paragraph_format
    pf.space_before = Pt(4)
    pf.space_after = Pt(2)
    pf.line_spacing = 1.0
    pic_run = p.add_run()
    pic_run.add_picture(path, width=Cm(width_cm))
    pic_run.add_break(WD_BREAK.LINE)
    set_run(p.add_run(cap), size=10.5, ea=EA_KAI)
    if len(fcell.paragraphs) == 1:
        tail = fcell.add_paragraph()
    else:
        tail = fcell.paragraphs[-1]
    tail.paragraph_format.line_spacing = Pt(2)
    for r in tail.runs:
        r.font.size = Pt(2)


def extract(path, start_marker, end_marker, extra=0):
    lines = io.open(path, encoding='utf-8-sig').read().split('\n')
    si = next(i for i, l in enumerate(lines) if start_marker in l)
    ei = next(i for i, l in enumerate(lines) if i >= si and end_marker in l)
    return textwrap.dedent('\n'.join(lines[si:ei + 1 + extra]))


def code_from_source(key):
    m = lambda mod, *parts: os.path.join(BE, mod, 'src', 'main', 'java', 'com', 'cqu', 'gradecloud', *parts)
    if key == 'gw-filter':
        return extract(m('gradecloud-gateway', 'gateway', 'filter', 'GatewaySecurityAndTraceFilter.java'),
                       '// 3. 剥离客户端可能伪造的内部头', 'metricsStore.record(', extra=2)
    if key == 'internal-sign':
        return extract(m('gradecloud-common', 'security', 'InternalSignUtil.java'),
                       'public static boolean verify(', 'signature.getBytes(StandardCharsets.UTF_8));', extra=1)
    if key == 'ctx-interceptor':
        return extract(m('gradecloud-api', 'api', 'support', 'MicroserviceContextInterceptor.java'),
                       'boolean hasValidInternalSign = InternalSignUtil.verify(', 'return false;', extra=1)
    if key == 'saga-student':
        return extract(m('gradecloud-academic', 'biz', 'service', 'StudentService.java'),
                       'if (dto.getBindUsername()', 'throw ex;', extra=1)
    if key == 'outbox-relay':
        return extract(m('gradecloud-score', 'outbox', 'OutboxRelayService.java'),
                       'public void enqueueNotification(', 'outboxMapper.insert(ev);', extra=1)
    if key == 'score-publish':
        return extract(m('gradecloud-score', 'biz', 'score', 'service', 'ScoreService.java'),
                       'for (Long sid : studentIds) {', 'return PublishResult.published(publishedRows);', extra=1)
    if key == 'ai-diagnosis':
        return extract(m('gradecloud-score', 'ai', 'AiDiagnosisService.java'),
                       '// 目标 GPA 推演公式', 'vo.setTargetAchievable(achievable);', extra=0)
    if key == 'circuit-drill':
        return extract(m('gradecloud-gateway', 'gateway', 'governance', 'GovernanceController.java'),
                       'return call.transformDeferred(', 'return Mono.just(Result.ok(data));', extra=2)
    raise KeyError(key)


def render(container, content):
    lines = content.split('\n')
    i = 0
    while i < len(lines):
        line = lines[i]
        s = line.strip()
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
            add_figure(container, png, cap, float(width))
        elif s.startswith('## '):
            h2(container, s[3:])
        elif s.startswith('# '):
            h1(container, s[2:])
        elif line.startswith('  - ') or line.startswith('    - '):
            bullet(container, s[2:], sub=True)
        elif s.startswith('- '):
            bullet(container, s[2:], sub=False)
        else:
            base_para(container, s)
        i += 1


def set_cell_text(cell, val, size=11, bold=True, align=WD_ALIGN_PARAGRAPH.CENTER):
    for p in list(cell.paragraphs)[1:]:
        p._element.getparent().remove(p._element)
    p = cell.paragraphs[0]
    p.alignment = align
    for r in list(p.runs):
        r._element.getparent().remove(r._element)
    set_run(p.add_run(val), size=size, bold=bold)


def fill_cover(tbl):
    # Row 0: col 3 = 班级, col 7 = 姓名, col 10 = 学号
    r0 = tbl.rows[0]
    set_cell_text(r0.cells[3], '2024级 计算机科学与技术03班', size=9.5, bold=True)
    set_cell_text(r0.cells[7], '严浩睿', size=10.5, bold=True)
    set_cell_text(r0.cells[10], '20240395', size=10.5, bold=True)
    # Row 2: col 1 = 软件名称
    r2 = tbl.rows[2]
    set_cell_text(r2.cells[1], '基于SpringCloud微服务架构的学生成绩管理系统', size=11, bold=True)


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


def main():
    doc = Document(TEMPLATE)
    tbl = doc.tables[0]
    fill_cover(tbl)

    # 放宽五大主章节表格行高约束，允许跨页自然生长
    for r in (7, 8, 9, 10, 11):
        trPr = tbl.rows[r]._tr.trPr
        if trPr is not None:
            for h in trPr.findall(qn('w:trHeight')):
                h.set(qn('w:hRule'), 'atLeast')

    sec_cells = [
        (tbl.rows[7].cells[0], SEC1),
        (tbl.rows[8].cells[0], SEC2),
        (tbl.rows[9].cells[0], SEC3_A + '\n' + SEC3_B),
        (tbl.rows[10].cells[0], SEC4),
        (tbl.rows[11].cells[0], SEC5),
    ]

    for idx, (cell, content) in enumerate(sec_cells):
        for p in list(cell.paragraphs)[1:]:
            p._element.getparent().remove(p._element)
        # 确保一级大块标题醒目加粗
        p0 = cell.paragraphs[0]
        if idx == 1:
            set_cell_text(cell, '二、开发和运行环境', size=12, bold=True, align=WD_ALIGN_PARAGRAPH.LEFT)
        elif idx == 2:
            set_cell_text(cell, '三、设计说明', size=12, bold=True, align=WD_ALIGN_PARAGRAPH.LEFT)
        else:
            for r in p0.runs:
                set_run(r, size=12, ea=EA_HEAD, bold=True)
        render(cell, content)

    for sec in doc.sections:
        add_page_number(sec)

    # 清理模板表外多余空白尾段落并压缩最后强制空段，避免产生空白尾页
    empties = [p for p in list(doc.paragraphs)[1:] if not p.text.strip()]
    for p in empties[:-1]:
        p._element.getparent().remove(p._element)
    if empties:
        tail = empties[-1]
        tail.paragraph_format.space_before = Pt(0)
        tail.paragraph_format.space_after = Pt(0)
        tail.paragraph_format.line_spacing = Pt(1)

    doc.save(OUT)
    print('已生成报告:', OUT)


if __name__ == '__main__':
    main()
