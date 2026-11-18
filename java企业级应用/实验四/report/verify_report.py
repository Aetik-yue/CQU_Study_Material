# -*- coding: utf-8 -*-
"""报告交付前自动校验（重拍轮新增，替代"目检背书"）：
1) PDF 全文文本断言零 '**' 残留（markdown 加粗标记必须全部解析为粗体）；
2) 封面行 0 单元格断言：三个标签完好 + 三个值正确 + 无 XXX/XXXX 占位残留；
3) 逐页图片边界检查：图片宽度不得超出版心（防溢出裁切）。
全部通过打印 VERIFY PASS，任何一项失败打印明细并以退出码 1 结束。
"""
import io
import re
import sys

import fitz
from docx import Document

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

ROOT = r'E:\严浩睿的珍藏学习资料\java企业级应用\实验四'
PDF = ROOT + r'\report\report_preview.pdf'
DOCX = ROOT + r'\20240395严浩睿4-基于SpringBoot的前后端分离学生成绩管理系统.docx'

failures = []

# ---- 1) 全文 '**' 残留断言（先剔除合法的 REST 路径通配符 /api/** 等）----
GLOB_RE = re.compile(r'\S*/\*\*')  # 形如 /api/** 的路径通配符是正文语义，非 markdown 残留
pdf = fitz.open(PDF)
hits = []
for i, page in enumerate(pdf, 1):
    text = GLOB_RE.sub('', page.get_text())
    if '**' in text:
        for line in text.split('\n'):
            if '**' in GLOB_RE.sub('', line):
                hits.append((i, line.strip()[:60]))
if hits:
    failures.append('** 残留 %d 处: %s' % (len(hits), hits[:5]))
print('check1 ** 残留:', 'NONE' if not hits else hits[:5])

# ---- 2) 封面单元格断言 ----
doc = Document(DOCX)
row0 = [c.text.strip() for c in doc.tables[0].rows[0].cells]
expect_labels = ['年级、专业、班级', '姓名', '学号']
expect_values = ['2024级 计算机科学与技术03班', '严浩睿', '20240395']
unique_cells = []
for t in row0:
    if t not in unique_cells:
        unique_cells.append(t)
for label in expect_labels:
    if label not in unique_cells:
        failures.append('封面标签缺失: %s (实际: %s)' % (label, unique_cells))
for value in expect_values:
    if value not in unique_cells:
        failures.append('封面值缺失: %s (实际: %s)' % (value, unique_cells))
for bad in ('XXX', 'XXXX'):
    if bad in unique_cells:
        failures.append('封面占位残留: %s' % bad)
print('check2 封面单元格:', unique_cells)

# ---- 3) 图片版心宽度断言（PDF 页宽 595pt，版心约 60~535pt）----
overflow = []
for i, page in enumerate(pdf, 1):
    pw = page.rect.width
    for img in page.get_images(full=True):
        xref = img[0]
        rects = page.get_image_rects(xref)
        for r in rects:
            if r.x0 < 55 or r.x1 > pw - 55:
                overflow.append((i, round(r.x0, 1), round(r.x1, 1), pw))
if overflow:
    failures.append('图片越界(页,x0,x1): %s' % overflow[:5])
print('check3 图片版心越界:', 'NONE' if not overflow else overflow[:5])

print('总页数:', len(pdf))
if failures:
    print('VERIFY FAIL')
    for f in failures:
        print(' -', f)
    sys.exit(1)
print('VERIFY PASS')
