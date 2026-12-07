# -*- coding: utf-8 -*-
"""变体实验：定位 row6 被推到新页的原因。"""
import os
import sys

import fitz
import win32com.client
from docx import Document
from docx.oxml.ns import qn

sys.stdout.reconfigure(encoding="utf-8")
BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
SRC = os.path.join(ROOT, "20240395严浩睿2-基于命令行的权限管理系统.docx")


def make_variant(name, mutate):
    doc = Document(SRC)
    mutate(doc)
    out = os.path.join(BASE, f"_v_{name}.docx")
    doc.save(out)
    return out


def strip_keepnext_head(doc):
    ps = list(doc.tables[0].rows[6]._tr.iter(qn("w:p")))
    for p in ps[:5]:
        pPr = p.find(qn("w:pPr"))
        if pPr is not None:
            kn = pPr.find(qn("w:keepNext"))
            if kn is not None:
                pPr.remove(kn)


def drop_row5_tail(doc):
    ps = list(doc.tables[0].rows[5]._tr.iter(qn("w:p")))
    for p in ps[-1:]:
        p.getparent().remove(p)


def drop_trheight(doc):
    for ri in (5, 6, 7):
        tr = doc.tables[0].rows[ri]._tr
        trPr = tr.find(qn("w:trPr"))
        if trPr is not None:
            for h in trPr.findall(qn("w:trHeight")):
                trPr.remove(h)


word = win32com.client.Dispatch("Word.Application")
word.Visible = False
word.DisplayAlerts = 0
try:
    for name, mut in [("A_nokeep", strip_keepnext_head),
                      ("B_notail", drop_row5_tail),
                      ("C_noheight", lambda d: (drop_trheight(d), strip_keepnext_head(d), drop_row5_tail(d)))]:
        path = make_variant(name, mut)
        pdf_path = path.replace(".docx", ".pdf")
        d = word.Documents.Open(path, ReadOnly=True)
        d.SaveAs(pdf_path, FileFormat=17)
        d.Close(False)
        pdf = fitz.open(pdf_path)
        page_no = next((i + 1 for i, pg in enumerate(pdf) if "三、实验过程或算法" in pg.get_text()), None)
        # 该页前一页的内容底部
        prev = pdf[page_no - 2]
        blocks = [b for b in prev.get_text("blocks") if b[4].strip()]
        bottom = max(b[3] for b in blocks) if blocks else 0
        print(f"{name}: 总页数={len(pdf)} 三 起始页={page_no} 前页内容底={bottom:.0f}pt")
        pdf.close()
finally:
    word.Quit()
