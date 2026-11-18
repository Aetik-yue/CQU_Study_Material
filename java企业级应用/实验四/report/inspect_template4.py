# -*- coding: utf-8 -*-
"""解析实验四报告模板结构（表格/段落/页面设置）。"""
import io
import os
import sys

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')
from docx import Document

BASE = os.path.dirname(os.path.abspath(__file__))
TPL = os.path.join(os.path.dirname(BASE), '学号姓名4-实验题目（实验报告模板）_-_2026秋版.docx')

d = Document(TPL)
print('tables:', len(d.tables))
t = d.tables[0]
print('rows:', len(t.rows), 'cols:', len(t.columns))
for i, r in enumerate(t.rows):
    cells = [c.text.strip().replace('\n', '/')[:40] for c in r.cells]
    out = []
    for c in cells:
        if not out or out[-1] != c:
            out.append(c)
    print(i, '|', ' || '.join(out))
print('--- paragraphs ---')
for p in d.paragraphs:
    if p.text.strip():
        print(repr(p.text.strip()[:70]))
print('--- sections ---')
for s in d.sections:
    print('page %.1f x %.1f cm, margins L%.1f R%.1f T%.1f B%.1f' % (
        s.page_width.cm, s.page_height.cm, s.left_margin.cm,
        s.right_margin.cm, s.top_margin.cm, s.bottom_margin.cm))
print('--- header ---')
for s in d.sections:
    for p in s.header.paragraphs:
        if p.text.strip():
            print('HEADER:', repr(p.text.strip()[:80]))
