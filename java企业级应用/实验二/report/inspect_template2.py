# -*- coding: utf-8 -*-
"""检查实验二报告模板结构。"""
import io
import os
import sys

import docx

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
d = docx.Document(os.path.join(ROOT, "实验报告2模版.docx"))

print("=== 节与页面 ===")
for i, s in enumerate(d.sections):
    print("节", i, "纸张:", round(s.page_width.cm, 1), "x", round(s.page_height.cm, 1),
          "边距: 左", round(s.left_margin.cm, 1), "右", round(s.right_margin.cm, 1),
          "上", round(s.top_margin.cm, 1), "下", round(s.bottom_margin.cm, 1))
    print("  页眉:", repr(" ".join(p.text for p in s.header.paragraphs)))

print("\n=== 顶层段落 ===")
for i, p in enumerate(d.paragraphs):
    print(i, repr(p.style.name), repr(p.text[:80]))

print("\n=== 表格结构 ===")
t = d.tables[0]
print("行数:", len(t.rows), "列数:", len(t.columns))
for i, row in enumerate(t.rows):
    seen = []
    for j, c in enumerate(row.cells):
        txt = c.text.replace("\n", "⏎")[:80]
        seen.append("[%d]%s" % (j, txt))
    print("行%d:" % i, " || ".join(seen))
