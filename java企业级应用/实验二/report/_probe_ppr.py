# -*- coding: utf-8 -*-
import sys
from lxml import etree
from docx import Document
from docx.oxml.ns import qn

sys.stdout.reconfigure(encoding="utf-8")
doc = Document(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验二\20240395严浩睿2-基于命令行的权限管理系统.docx")

def pPr_of(p):
    pPr = p.find(qn("w:pPr"))
    if pPr is None:
        return "(none)"
    parts = []
    for ch in pPr.iterchildren():
        name = ch.tag.split("}")[1]
        parts.append(name + str({k.split("}")[1]: v for k, v in ch.attrib.items()}))
    return " ".join(parts)

tbl = doc.tables[0]
ps5 = list(tbl.rows[5]._tr.iter(qn("w:p")))
ps6 = list(tbl.rows[6]._tr.iter(qn("w:p")))
print("== row5 最后 4 段 ==")
for p in ps5[-4:]:
    t = "".join(n.text or "" for n in p.iter(qn("w:t")))
    print(repr(t.strip()[:40]), "|", pPr_of(p))
print("== row6 前 3 段 ==")
for p in ps6[:3]:
    t = "".join(n.text or "" for n in p.iter(qn("w:t")))
    print(repr(t.strip()[:40]), "|", pPr_of(p))
