# -*- coding: utf-8 -*-
"""实验五报告交付前自动校验：
1) PDF 全文零 '**' markdown 残留（剔除 /api/** 等路径通配符）；
2) 封面行 0 单元格断言（标签完整、学号姓名班级准确、无 XXX/XXXX 占位残留）；
3) 逐页图片边界检查（不超版心裁切）；
4) 模板末尾“实验报告填写说明”已清除。
"""
import io
import os
import re
import sys

import fitz
from docx import Document

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
PDF = os.path.join(BASE, 'report_preview.pdf')
DOCX = os.path.join(ROOT, '5-20240395严浩睿-基于网络爬虫的新闻网站.docx')

failures = []
GLOB_RE = re.compile(r'\S*/\*\*')
pdf = fitz.open(PDF)

hits = []
for i, page in enumerate(pdf, 1):
    text = GLOB_RE.sub('', page.get_text())
    if '**' in text:
        for line in text.split('\n'):
            if '**' in GLOB_RE.sub('', line):
                hits.append((i, line.strip()[:60]))
if hits:
    failures.append(f'** 残留 {len(hits)} 处: {hits[:5]}')
print('check1 ** 残留:', 'NONE' if not hits else hits[:5])

doc = Document(DOCX)
row0 = [c.text.strip() for c in doc.tables[0].rows[0].cells]
unique_cells = []
for t in row0:
    if t not in unique_cells:
        unique_cells.append(t)
for expect in ('年级、专业、班级', '姓名', '学号', '2024级 计算机科学与技术03班', '严浩睿', '20240395'):
    if expect not in unique_cells:
        failures.append(f'封面字段缺失: {expect} (实际: {unique_cells})')
for bad in ('XXX', 'XXXX'):
    if bad in unique_cells:
        failures.append(f'封面占位残留: {bad}')
print('check2 封面单元格:', unique_cells)

overflow = []
for i, page in enumerate(pdf, 1):
    pw = page.rect.width
    for img in page.get_images(full=True):
        for r in page.get_image_rects(img[0]):
            if r.x0 < 50 or r.x1 > pw - 50:
                overflow.append((i, round(r.x0, 1), round(r.x1, 1), round(pw, 1)))
if overflow:
    failures.append(f'图片越界(页,x0,x1,pw): {overflow[:5]}')
print('check3 图片版心越界:', 'NONE' if not overflow else overflow[:5])

tail_bad = [p.text.strip() for p in doc.paragraphs if '实验报告填写说明' in p.text]
if tail_bad:
    failures.append('模板末尾填写说明未清除')
print('check4 模板说明清理:', 'OK' if not tail_bad else tail_bad)

bt_hits = []
hdr_bad = []
for i, page in enumerate(pdf, 1):
    t = page.get_text()
    if '`' in t:
        bt_hits.append(i)
    if '实验报告 4' in t or '实验报告4' in t:
        hdr_bad.append(i)
if bt_hits:
    failures.append(f'反引号 ` 残留页码: {bt_hits[:5]}')
if hdr_bad:
    failures.append(f'页眉仍含“实验报告 4”页码: {hdr_bad[:5]}')
print('check5 反引号残留:', 'NONE' if not bt_hits else bt_hits)
print('check6 页眉编号:', '实验报告 5 OK' if not hdr_bad else hdr_bad)

last_text = pdf[-1].get_text().replace('实验报告 5', '').strip()
if len(last_text) < 30:
    failures.append(f'最后一页疑为空白尾页 (第 {len(pdf)} 页正文仅 {len(last_text)} 字符)')
print('check7 末页非空白:', f'第 {len(pdf)} 页 ({len(last_text)} 字符)')

print('总页数:', len(pdf))
if failures:
    print('VERIFY FAIL')
    for f in failures:
        print(' -', f)
    sys.exit(1)
print('VERIFY PASS')
