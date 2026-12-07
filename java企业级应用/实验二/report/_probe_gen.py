# -*- coding: utf-8 -*-
"""探查生成的 docx：row5 尾部段落（模板元说明）与 row6 起始、cantSplit。"""
import sys
from docx import Document
from docx.oxml.ns import qn

sys.stdout.reconfigure(encoding="utf-8")
doc = Document(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验二\20240395严浩睿2-基于命令行的权限管理系统.docx")
tbl = doc.tables[0]
for ri in (5, 6):
    tr = tbl.rows[ri]._tr
    trPr = tr.find(qn("w:trPr"))
    cant = trPr is not None and trPr.find(qn("w:cantSplit")) is not None
    ps = tr.findall(qn("w:p"))
    print(f"row{ri} cantSplit={cant} 段落数={len(ps)}")
    rng = range(max(0, len(ps) - 12), min(len(ps), 12)) if ri == 5 else range(0, 6)
    for pi in rng:
        p = ps[pi]
        t = "".join(n.text or "" for n in p.iter(qn("w:t")))
        pPr = p.find(qn("w:pPr"))
        pbb = pPr is not None and pPr.find(qn("w:pageBreakBefore")) is not None
        brs = [b for b in p.iter(qn("w:br")) if b.get(qn("w:type")) == "page"]
        print(f"  p{pi} pbb={pbb} pageBr={len(brs)} {t.strip()[:64]!r}")
