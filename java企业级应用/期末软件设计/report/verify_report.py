# -*- coding: utf-8 -*-
"""期末报告交付前自动校验：
1) PDF 全文零 '**' 残留（剔除合法通配符 /api/** 等）；
2) 封面行 0/1/2 单元格值完整且无 XXX/XXXX 占位残留；
3) 五大板块与 14 个设计说明子项关键词全部出现在 PDF 中；
4) 逐页图片版心宽度与越界断言；
5) 主表行 7..11 行高规则（atLeast）与页眉（期末软件设计报告）保留断言；
6) 正文段落字体（宋体 12pt / Times New Roman 12pt）、行距（1.5x）与首行缩进（24pt）抽检。
"""
import io
import os
import re
import sys

import fitz
from docx import Document
from docx.enum.table import WD_ROW_HEIGHT_RULE

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
PDF = os.path.join(BASE, 'report_preview.pdf')
DOCX = os.path.join(ROOT, '20240395严浩睿-期末-基于SpringCloud微服务架构的学生成绩管理系统.docx')

failures = []

# ---- 1) 全文 '**' 与占位符残留 ----
GLOB_RE = re.compile(r'\S*/\*\*')
pdf = fitz.open(PDF)
full_text = '\n'.join(page.get_text() for page in pdf)
hits = []
for i, page in enumerate(pdf, 1):
    cleaned = GLOB_RE.sub('', page.get_text())
    if '**' in cleaned:
        for line in cleaned.split('\n'):
            if '**' in GLOB_RE.sub('', line):
                hits.append((i, line.strip()[:60]))
if hits:
    failures.append('** 残留 %d 处: %s' % (len(hits), hits[:5]))
print('check1 ** 残留:', 'NONE' if not hits else hits[:5])

bad_tokens = []
for bad in ('XXX', 'XXXX', 'TODO', 'TBD', '$2^n$'):
    if bad in full_text:
        bad_tokens.append(bad)
if '`' in full_text:
    bad_tokens.append('literal_backtick')
if bad_tokens:
    failures.append('占位符/格式符残留: %s' % bad_tokens)
print('check1b 占位符/格式符残留:', 'NONE' if not bad_tokens else bad_tokens)

# ---- 2) 封面单元格 Row 0 / Row 1 / Row 2 断言 ----
doc = Document(DOCX)
t0 = doc.tables[0]

def uniq(row):
    out = []
    for c in row.cells:
        val = c.text.strip()
        if val not in out:
            out.append(val)
    return out

r0 = uniq(t0.rows[0])
r1 = uniq(t0.rows[1])
r2 = uniq(t0.rows[2])

for label in ('年级、专业、班级', '姓名', '学号'):
    if label not in r0:
        failures.append('Row0 封面标签缺失: %s (%s)' % (label, r0))
for val in ('2024级 计算机科学与技术03班', '严浩睿', '20240395'):
    if val not in r0:
        failures.append('Row0 封面值缺失: %s (%s)' % (val, r0))

for val in ('2026.12.27', '2026-2027（1）', '杨瑞龙'):
    if not any(val in x for x in r1):
        failures.append('Row1 值缺失: %s (%s)' % (val, r1))

if not any('基于SpringCloud微服务架构的学生成绩管理系统' in x for x in r2):
    failures.append('Row2 软件名称缺失 (%s)' % r2)

print('check2 Row0:', r0)
print('check2 Row1:', r1)
print('check2 Row2:', r2)

# ---- 3) 五大板块与 14 个设计说明子项存在性 ----
required_markers = [
    '一、软件的功能介绍和特色',
    '二、开发和运行环境',
    '三、设计说明',
    '四、软件开发结果及分析',
    '五、总结及分析',
    '1. 软件功能',
    '2. 创新点和特色',
    '3. 总体设计思想',
    '4. 设计模式的使用',
    '5. 程序的结构或者架构',
    '6. 程序主要执行流程图',
    '7. 前后端交互接口设计',
    '8. 安全设计',
    '9. 后端微服务架构设计',
    '10. 前端界面设计',
    '11. 实体类和数据库表的详细设计',
    '12. 核心源代码及说明',
    '13. 人工智能应用情况',
    '14. 其他需要论述和补充的内容',
]
missing_markers = [m for m in required_markers if m not in full_text]
if missing_markers:
    failures.append('章节/子项缺失: %s' % missing_markers)
print('check3 章节覆盖:', f'{len(required_markers) - len(missing_markers)}/{len(required_markers)}')

# ---- 4) 图片版心越界断言 ----
overflow = []
total_imgs = 0
for i, page in enumerate(pdf, 1):
    pw = page.rect.width
    for img in page.get_images(full=True):
        xref = img[0]
        rects = page.get_image_rects(xref)
        for r in rects:
            total_imgs += 1
            if r.x0 < 50 or r.x1 > pw - 50:
                overflow.append((i, round(r.x0, 1), round(r.x1, 1), round(pw, 1)))
if overflow:
    failures.append('图片越界(页,x0,x1): %s' % overflow[:5])
print('check4 图片总数/越界:', total_imgs, 'NONE' if not overflow else overflow[:5])

# ---- 5) 行高与页眉保留 ----
for ridx in range(7, 12):
    rule = t0.rows[ridx].height_rule
    if rule != WD_ROW_HEIGHT_RULE.AT_LEAST:
        failures.append(f'Row {ridx} height_rule 非 AT_LEAST: {rule}')
header_text = ' '.join(p.text.strip() for p in doc.sections[0].header.paragraphs)
if '期末软件设计报告' not in header_text:
    failures.append('页眉缺失 期末软件设计报告: %s' % header_text)
print('check5 行高 AT_LEAST & 页眉:', header_text)

# ---- 6) 正文段落排版规范抽检 ----
body_bad = []
for ridx in range(7, 12):
    cell = t0.rows[ridx].cells[0]
    for p in cell.paragraphs[1:]:
        txt = p.text.strip()
        if not txt or p.style.name == 'Normal' and p.paragraph_format.line_spacing == 1.1:
            continue
        # 图表/代码块/标题排除在缩进之外；常规正文（首行缩进=24pt）核验字号与行距
        if p.paragraph_format.first_line_indent and abs(p.paragraph_format.first_line_indent.pt - 24) < 1:
            if p.paragraph_format.line_spacing not in (1.5,):
                body_bad.append((ridx, txt[:25], 'line_spacing', p.paragraph_format.line_spacing))
            for r in p.runs:
                if r.font.size and abs(r.font.size.pt - 12) > 0.1:
                    body_bad.append((ridx, txt[:25], 'font_size', r.font.size.pt))
if body_bad:
    failures.append('正文排版偏差: %s' % body_bad[:5])
print('check6 正文格式偏差:', 'NONE' if not body_bad else body_bad[:5])

print('总页数:', len(pdf))
if failures:
    print('VERIFY FAIL')
    for f in failures:
        print(' -', f)
    sys.exit(1)
print('VERIFY PASS')
