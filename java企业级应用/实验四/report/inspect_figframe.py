# -*- coding: utf-8 -*-
"""解剖嵌套图框表格 XML：trPr/cantSplit、tcW、行距、图片 extent、tblGrid。"""
import io
import re
import sys

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

from docx import Document
from docx.oxml.ns import qn

d = Document(r'..\20240395严浩睿4-基于SpringBoot的前后端分离学生成绩管理系统.docx')
tbl = d.tables[0]
cell3 = tbl.rows[8].cells[0]
nests = cell3.tables
print('大单元格内嵌套表数量:', len(nests))

for idx in (5, 6):
    t = nests[idx]
    tr = t.rows[0]._tr
    trPr = tr.find(qn('w:trPr'))
    print('---- nest', idx, '----')
    print('trPr:', trPr.xml[:200] if trPr is not None else None)
    tcPr = t.cell(0, 0)._tc.find(qn('w:tcPr'))
    if tcPr is not None and tcPr.find(qn('w:tcW')) is not None:
        print('tcW:', tcPr.find(qn('w:tcW')).xml)
    p = t.cell(0, 0).paragraphs[0]
    print('行距:', p.paragraph_format.line_spacing, p.paragraph_format.line_spacing_rule)
    xml = p._p.xml
    m = re.search(r'<wp:extent cx="(\d+)" cy="(\d+)"', xml)
    if m:
        print('图片 EMU:', int(m.group(1)) / 914400 * 2.54, 'cm x', int(m.group(2)) / 914400 * 2.54, 'cm')
    tblPr = t._tbl.find(qn('w:tblPr'))
    print('nested tblPr:', tblPr.xml[:300])
    grid = t._tbl.find(qn('w:tblGrid'))
    print('tblGrid:', grid.xml[:200])
