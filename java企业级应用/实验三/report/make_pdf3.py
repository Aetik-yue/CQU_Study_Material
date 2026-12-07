# -*- coding: utf-8 -*-
"""docx → PDF（Word COM 保真转换）→ pages/ 页面 PNG（PyMuPDF 目检用）。"""
import io
import os
import sys

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

import fitz  # PyMuPDF

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
DOCX = os.path.join(ROOT, "20240395严浩睿3-基于RBAC的学生成绩管理系统.docx")
PDF = os.path.join(BASE, "report_preview.pdf")
PAGES = os.path.join(BASE, "pages")

import win32com.client  # noqa: E402

word = win32com.client.Dispatch("Word.Application")
word.Visible = False
try:
    doc = word.Documents.Open(DOCX, ReadOnly=1)
    doc.SaveAs2(PDF, FileFormat=17)
    doc.Close(False)
    print("PDF ok:", PDF)
finally:
    word.Quit()

os.makedirs(PAGES, exist_ok=True)
for f in os.listdir(PAGES):
    os.remove(os.path.join(PAGES, f))
pdf = fitz.open(PDF)
print("total pages:", pdf.page_count)
for i in range(pdf.page_count):
    page = pdf[i]
    pix = page.get_pixmap(dpi=110)
    pix.save(os.path.join(PAGES, f"page_{i+1:02d}.png"))
print("pages rendered to", PAGES)
