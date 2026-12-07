# -*- coding: utf-8 -*-
"""诊断：dump 文档 body 末尾的块级元素与表格 row9 的属性。"""
import io
import sys

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

from docx import Document
from docx.oxml.ns import qn

DOCX = r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\20240395严浩睿3-基于RBAC的学生成绩管理系统.docx"
d = Document(DOCX)

body = d.element.body
children = list(body)
print("body 块级元素总数:", len(children))
for i, ch in enumerate(children[-6:]):
    tag = ch.tag.split("}")[1]
    info = ""
    if tag == "p":
        texts = ch.findall(".//" + qn("w:t"))
        info = "text=" + repr("".join(t.text or "" for t in texts))[:60]
        br = ch.findall(".//" + qn("w:br"))
        pgbr = [b for b in br if b.get(qn("w:type")) == "page"]
        if pgbr:
            info += " [PAGE BREAK!]"
        sect = ch.find(".//" + qn("w:sectPr"))
        if sect is not None:
            info += " [sectPr]"
    if tag == "tbl":
        info = f"rows={len(ch.findall(qn('w:tr')))}"
    print(f"-{i}: <{tag}> {info}")

# row9 行高设置
t = d.tables[0]
for ri in (8, 9):
    tr = t.rows[ri]._tr
    trPr = tr.find(qn("w:trPr"))
    h = trPr.find(qn("w:trHeight")) if trPr is not None else None
    cant = trPr.find(qn("w:cantSplit")) if trPr is not None else None
    print(f"row{ri}: trHeight={h.get(qn('w:val')) if h is not None else None}, "
          f"hRule={h.get(qn('w:hRule')) if h is not None else None}, cantSplit={cant is not None}")
