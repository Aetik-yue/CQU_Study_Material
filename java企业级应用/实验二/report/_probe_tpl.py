# -*- coding: utf-8 -*-
"""探查模板 docx 的分页符/段落结构，定位第三部分前的硬分页。"""
import sys
from docx import Document
from docx.oxml.ns import qn

sys.stdout.reconfigure(encoding="utf-8")
doc = Document(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验二\实验报告2模版.docx")

body = doc.element.body
idx = 0
for child in body.iterchildren():
    tag = child.tag.split("}")[1]
    if tag == "tbl":
        rows = child.findall(qn("w:tr"))
        print(f"[{idx}] TABLE rows={len(rows)}")
        for ri, tr in enumerate(rows):
            texts = []
            for p in tr.iter(qn("w:p")):
                t = "".join(n.text or "" for n in p.iter(qn("w:t")))
                if t.strip():
                    texts.append(t.strip()[:30])
            pb = [p for p in tr.iter() if p.tag == qn("w:br") and p.get(qn("w:type")) == "page"]
            pbb = [p for p in tr.iter(qn("w:pPr")) if p.find(qn("w:pageBreakBefore")) is not None]
            trh = tr.find(qn("w:trPr"))
            h = None
            if trh is not None:
                hh = trh.find(qn("w:trHeight"))
                if hh is not None:
                    h = (hh.get(qn("w:val")), hh.get(qn("w:hRule")))
            print(f"    row{ri} height={h} pageBr={len(pb)} pbb={len(pbb)} text={texts[:4]}")
    elif tag == "p":
        t = "".join(n.text or "" for n in child.iter(qn("w:t")))
        brs = [b for b in child.iter(qn("w:br")) if b.get(qn("w:type")) == "page"]
        pPr = child.find(qn("w:pPr"))
        pbb = pPr is not None and pPr.find(qn("w:pageBreakBefore")) is not None
        if t.strip() or brs or pbb:
            print(f"[{idx}] P pageBr={len(brs)} pbb={pbb} text={t.strip()[:60]!r}")
    else:
        print(f"[{idx}] {tag}")
    idx += 1
