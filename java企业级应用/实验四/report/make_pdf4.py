# -*- coding: utf-8 -*-
"""docx → PDF（Word COM）→ 逐页渲染 PNG 供目检。"""
import io
import os
import sys

import win32com.client
import fitz

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
DOCX = os.path.join(ROOT, '20240395严浩睿4-基于SpringBoot的前后端分离学生成绩管理系统.docx')
PDF = os.path.join(BASE, 'report_preview.pdf')
PAGES = os.path.join(BASE, 'pages')
os.makedirs(PAGES, exist_ok=True)

# 清理旧页面图片
for f in os.listdir(PAGES):
    if f.endswith('.png'):
        os.remove(os.path.join(PAGES, f))

# 1) Word 转 PDF
word = win32com.client.Dispatch('Word.Application')
word.Visible = False
word.DisplayAlerts = 0
try:
    doc = word.Documents.Open(DOCX, ReadOnly=True)
    doc.SaveAs(PDF, FileFormat=17)
    doc.Close(False)
finally:
    word.Quit()
print('PDF 已生成:', PDF, os.path.getsize(PDF) // 1024, 'KB')

# 2) 逐页渲染
pdf = fitz.open(PDF)
print('总页数:', len(pdf))
for i, page in enumerate(pdf):
    pix = page.get_pixmap(matrix=fitz.Matrix(1.45, 1.45))
    out = os.path.join(PAGES, 'page%02d.png' % (i + 1))
    pix.save(out)
print('页面图片已输出到', PAGES)
