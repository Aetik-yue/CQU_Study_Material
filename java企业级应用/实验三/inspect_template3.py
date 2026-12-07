# -*- coding: utf-8 -*-
"""检查实验三模板 docx 的表格结构（封面填写定位）与段落清单。"""
import docx

path = r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\学号姓名3-实验题目（实验报告模板）_-_2026秋版.docx"
d = docx.Document(path)
print("paragraphs:", len(d.paragraphs), "tables:", len(d.tables))
t = d.tables[0]
print("table0 rows:", len(t.rows))
for i, row in enumerate(t.rows):
    cells = []
    for j, c in enumerate(row.cells):
        txt = c.text.strip().replace("\n", "⏎")[:22]
        cells.append(f"[{j}]{txt}")
    print(f"row{i} ({len(row.cells)} cells):", " | ".join(cells[:6]))
for i, p in enumerate(d.paragraphs):
    if p.text.strip():
        print(f"para{i}: {p.text.strip()[:50]}")
