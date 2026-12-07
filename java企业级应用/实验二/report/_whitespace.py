# -*- coding: utf-8 -*-
"""逐页量化 PDF 每页内容覆盖高度，找出大段空白页。"""
import sys
import pymupdf

sys.stdout.reconfigure(encoding="utf-8")
doc = pymupdf.open("report_preview.pdf")
print("页数:", len(doc))
for i, page in enumerate(doc, 1):
    h = page.rect.height
    blocks = [b for b in page.get_text("blocks") if b[4].strip()]
    imgs = page.get_image_info()
    boxes = [b[:4] for b in blocks] + [im["bbox"] for im in imgs]
    if not boxes:
        print(f"p{i:02d} 空页")
        continue
    # 计算正文区域内的最大垂直空隙
    boxes.sort(key=lambda b: b[1])
    gaps = []
    prev_bottom = boxes[0][3]
    first_top = boxes[0][1]
    for b in boxes[1:]:
        if b[1] > prev_bottom + 5:
            gaps.append((prev_bottom, b[1], b[1] - prev_bottom))
        prev_bottom = max(prev_bottom, b[3])
    last_bottom = max(b[3] for b in boxes)
    maxgap = max((g[2] for g in gaps), default=0)
    # 页面可用高度粗略: 842pt A4
    tail_white = h - 60 - last_bottom  # 减去页脚
    head_white = first_top - 85        # 减去页眉
    flag = " <<<" if maxgap > 150 or tail_white > 220 else ""
    print(f"p{i:02d} 内容底={last_bottom:5.0f} 尾白={tail_white:6.0f}pt 最大隙={maxgap:5.0f}pt 隙位置={[(round(a),round(b)) for a,b,_ in gaps if b-a>100]}{flag}")
