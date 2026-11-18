# -*- coding: utf-8 -*-
"""基于实验报告模板生成《Java企业级应用》实验四实验报告。

策略（沿用实验一流水线）：直接打开教师模板 docx，保留封面表格与一、二部分，
把三、四两部分内容渲染进对应大单元格（保留模板页眉/页边距/版式）。
"""
import io
import os
import re
import sys

from docx import Document
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt

# 多行 python -c 会静默失败，统一以文件方式运行
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

from report_content4 import CONTENT
from report_content4b import CONTENT_SI

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
BE = os.path.join(ROOT, 'gradeboot')
SRC = os.path.join(BE, 'src', 'main', 'java', 'com', 'cqu', 'gradeboot')
UI = os.path.join(ROOT, 'gradeboot-ui', 'src')
FIG_D = os.path.join(BASE, 'figs', 'diagrams')
FIG_S = os.path.join(BASE, 'figs', 'screens')
TEMPLATE = os.path.join(ROOT, '学号姓名4-实验题目（实验报告模板）_-_2026秋版.docx')
OUT = os.path.join(ROOT, '20240395严浩睿4-基于SpringBoot的前后端分离学生成绩管理系统.docx')

EA_BODY = '宋体'
EA_HEAD = '黑体'
EA_KAI = '楷体'
ASCII_BODY = 'Times New Roman'
ASCII_CODE = 'Consolas'
LINE = Pt(20)
CODE_LINE = Pt(12.5)
CODE_SIZE = 8.5
MAX_TABLE_W = 14.0
MAX_FIG_PX = 3600  # 超过则等比缩放（4096px 裁切坑）

DIAGRAMS = {'01-func-org.png', '02-architecture.png', '03-deploy.png',
            '04-seq-login.png', '05-seq-publish.png', '06-seq-import.png',
            '07-class-auth.png', '08-er.png'}


def set_run(run, size=12, ea=EA_BODY, ascii_=ASCII_BODY, bold=False, italic=False, color=None):
    run.font.name = ascii_
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.italic = italic
    if color is not None:
        run.font.color.rgb = color
    run._element.rPr.rFonts.set(qn('w:eastAsia'), ea)
    return run


# 内容源里的 **加粗** 内联标记（mini-markup）：渲染为粗体 run，成对才生效
BOLD_RE = re.compile(r'\*\*(.+?)\*\*')


def add_rich_runs(p, text, size=12, ea=EA_BODY, ascii_=ASCII_BODY, bold=False):
    """把带 **加粗** 标记的文本拆成多 run 写入段落；无标记时与单 run 行为一致。"""
    pos = 0
    matched = False
    for m in BOLD_RE.finditer(text):
        matched = True
        if m.start() > pos:
            set_run(p.add_run(text[pos:m.start()]), size=size, ea=ea, ascii_=ascii_, bold=bold)
        set_run(p.add_run(m.group(1)), size=size, ea=ea, ascii_=ascii_, bold=True)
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
                     before=14, after=6, keep=True, line=Pt(22))


def h2(container, text):
    return base_para(container, text, size=12, indent=False, ea=EA_BODY,
                     bold=True, align=WD_ALIGN_PARAGRAPH.LEFT, before=10, after=4, keep=True)


def bullet(container, text):
    p = container.add_paragraph()
    pf = p.paragraph_format
    pf.line_spacing = LINE
    pf.space_before = Pt(0)
    pf.space_after = Pt(0)
    pf.left_indent = Pt(24)
    pf.first_line_indent = Pt(-12)
    set_run(p.add_run('• '))
    add_rich_runs(p, text)
    return p


def caption(container, text):
    return base_para(container, text, size=10.5, indent=False, ea=EA_KAI,
                     align=WD_ALIGN_PARAGRAPH.CENTER, before=2, after=10)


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
    path = os.path.join(FIG_D if png in DIAGRAMS else FIG_S, png)
    MAX_FIG_H_CM = 19.5  # 嵌入高度上限（A4 版心内，防跨页截断）
    try:
        from PIL import Image
        im = Image.open(path)
        # 超宽图片等比缩放，规避 4096px 裁切
        if im.size[0] > MAX_FIG_PX:
            import tempfile
            scale = MAX_FIG_PX / im.size[0]
            tmp = os.path.join(tempfile.gettempdir(), 'r4_' + png)
            im.resize((MAX_FIG_PX, int(im.size[1] * scale))).save(tmp)
            path = tmp
        # 高度自适应：全页截图偏高，按纵横比收窄宽度，保证嵌入高度不超版心
        w_px, h_px = Image.open(path).size
        est_h = width_cm * h_px / w_px
        if est_h > MAX_FIG_H_CM:
            width_cm = min(MAX_FIG_H_CM * w_px / h_px, 14.5)
    except Exception as e:
        print('[warn] figure sizing skipped:', png, e)
    # 图片与图注装入 1×1 无边框嵌套表格，行设 cantSplit——模板把三/四部分
    # 全部内容放在一个巨型单元格中，Word 对跨页单元格内段落的 keepNext/
    # keepLines 支持不可靠（实测两次出现"图压页底、注被挤到下页"）；
    # 表格行级 cantSplit 是硬保证：整行放不下剩余空间时整体移入下一页。
    frame = container.add_table(rows=1, cols=1)
    frame.alignment = WD_TABLE_ALIGNMENT.CENTER
    frame.autofit = False
    tr_pr = frame.rows[0]._tr.get_or_add_trPr()
    tr_pr.append(OxmlElement('w:cantSplit'))
    frame.columns[0].width = Cm(min(width_cm + 1.0, MAX_TABLE_W))
    fcell = frame.cell(0, 0)
    fcell.width = Cm(min(width_cm + 1.0, MAX_TABLE_W))
    p = fcell.paragraphs[0]
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    pf = p.paragraph_format
    pf.space_before = Pt(6)
    pf.space_after = Pt(2)
    # 关键：嵌套单元格段落继承模板 Normal 的固定行距会把行内大图裁成一行高
    # （实测时序图/Swagger 图只剩残片）——显式单倍行距让行高随图片扩展
    pf.line_spacing = 1.0
    pic_run = p.add_run()
    pic_run.add_picture(path, width=Cm(width_cm))
    pic_run.add_break(WD_BREAK.LINE)
    set_run(p.add_run(cap), size=10.5, ea=EA_KAI)
    # OOXML 要求单元格以段落结尾：图段落之外必须再补一个空段（压到 2pt 行距
    # 避免图组下缘留大空隙）。注意 paragraphs[-1] 在只有图段落时就是图段落
    # 本身——直接覆盖会把图行距改成 4pt 固定值、图片被裁成残片（已实测踩坑）
    if len(fcell.paragraphs) == 1:
        tail = fcell.add_paragraph()
    else:
        tail = fcell.paragraphs[-1]
    tail.paragraph_format.line_spacing = Pt(2)
    for r in tail.runs:
        r.font.size = Pt(2)


# ---------------------------------------------------------------- 源码提取

def extract(path, start_marker, end_marker, extra=0):
    lines = io.open(path, encoding='utf-8-sig').read().split('\n')
    si = next(i for i, l in enumerate(lines) if start_marker in l)
    ei = next(i for i, l in enumerate(lines) if i >= si and end_marker in l)
    return '\n'.join(lines[si:ei + 1 + extra])


def code_from_source(key):
    j = lambda *parts: os.path.join(SRC, *parts)
    u = lambda *parts: os.path.join(UI, *parts)
    if key == 'yml-jwt':
        raw = io.open(os.path.join(BE, 'src', 'main', 'resources', 'application.yml'),
                      encoding='utf-8-sig').read().split('\n')
        si = next(i for i, l in enumerate(raw) if l.startswith('jwt:'))
        ei = next(i for i, l in enumerate(raw) if i > si and l and not l.startswith(' '))
        return '\n'.join(raw[si:ei])
    if key == 'mp-config':
        return extract(j('config', 'MybatisPlusConfig.java'),
                       'public MybatisPlusInterceptor mybatisPlusInterceptor', 'return interceptor;', extra=1)
    if key == 'aspect':
        return extract(j('security', 'PermissionAspect.java'),
                       'public Object checkPermission', 'return joinPoint.proceed();', extra=1)
    if key == 'rotate':
        return extract(j('security', 'RefreshTokenService.java'),
                       'public TokenResponse rotate(String rawToken)',
                       'return issueNewPairAndRemember(row.getUserId(), oldHash, accessToken);', extra=0)
    if key == 'cas':
        return extract(j('biz', 'score', 'service', 'ScoreService.java'),
                       'LambdaUpdateWrapper<BizScore> fields = new LambdaUpdateWrapper',
                       'bizScoreMapper.update(null, recalc);', extra=0)
    if key == 'myrank-sql':
        return extract(j('biz', 'mapper', 'BizScoreMapper.java'),
                       '@Select("SELECT sc.class_id AS classId', 'ORDER BY sc.class_id")', extra=0)
    if key == 'evaluator':
        return extract(j('biz', 'warn', 'WarningEvaluator.java'),
                       '// 2) 单科不及格评估', 'failWarnings++;', extra=0)
    if key == 'ensure-routes':
        return extract(u('stores', 'permission.js'),
                       'ensureRoutes(router) {', 'this.routesReady = true', extra=0)
    if key == 'singleflight':
        return extract(u('api', 'request.js'),
                       '首个 401 发起 auth.doRefresh(),并发 401 共享同一 Promise',
                       'return refreshPromise', extra=0)
    raise KeyError(key)


# ---------------------------------------------------------------- 渲染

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
        elif s.startswith('- '):
            bullet(container, s[2:])
        else:
            base_para(container, s)
        i += 1


# ---------------------------------------------------------------- 主流程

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
    return p


def fill_cover(tbl):
    """封面行 0（模板结构，dump 实测）：标签在格 0/4/7（年级、专业、班级 / 姓名 / 学号），
    值格在 2/6/8（0-1、2-3、4-5 为水平合并区）。原实现写 1/3/5 会覆盖标签列、
    且样例占位 XXX/XXXX 残留在真正的值格里——两者都属封面硬伤。"""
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

    # 删除模板末尾的“实验报告填写说明”块（填写指引，非报告内容）
    kill = False
    for p in list(doc.paragraphs):
        t = p.text.strip()
        if t.startswith('实验报告填写说明'):
            kill = True
        if kill and t:
            p._element.getparent().remove(p._element)

    tbl = doc.tables[0]
    fill_cover(tbl)

    # 放宽 三/四 两行行高约束
    for r in (8, 9):
        trPr = tbl.rows[r]._tr.trPr
        if trPr is not None:
            for h in trPr.findall(qn('w:trHeight')):
                h.set(qn('w:hRule'), 'atLeast')

    cell3 = tbl.rows[8].cells[0]   # 三、实验过程或算法
    cell4 = tbl.rows[9].cells[0]   # 四、实验结果及分析……

    for cell in (cell3, cell4):
        # 保留首段（"三、实验过程或算法"标题），删除其余说明文字
        for p in list(cell.paragraphs)[1:]:
            p._element.getparent().remove(p._element)

    # 第四部分另起一页
    cell4.paragraphs[0].paragraph_format.page_break_before = True

    render(cell3, CONTENT)
    render(cell4, CONTENT_SI)

    for sec in doc.sections:
        add_page_number(sec)

    doc.save(OUT)
    print('已生成:', OUT)
    print('三段内容段落数:', len(cell3.paragraphs), '四段内容段落数:', len(cell4.paragraphs),
          '表格数:', len(doc.tables))


if __name__ == '__main__':
    main()
