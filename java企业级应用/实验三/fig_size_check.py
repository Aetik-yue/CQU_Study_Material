# -*- coding: utf-8 -*-
"""检查全部图表 PNG 的像素尺寸与目标厘米高度（宽 10/11/12/14cm 时）。"""
import pathlib
from PIL import Image

base = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\docs\diagrams")
CONTENT_AREA_CM = 23.0  # A4 内容区近似可用高度

for p in sorted(base.glob("*.png")):
    w, h = Image.open(p).size
    ratio = h / w
    print(f"{p.name}: {w}x{h} (ratio {ratio:.2f})")
    for cm in (10.0, 11.0, 12.0, 13.0, 14.0):
        hh = cm * ratio
        flag = "OVER" if hh > CONTENT_AREA_CM else "ok"
        if cm in (12.0, 14.0) or flag == "OVER":
            print(f"   width {cm}cm -> height {hh:.1f}cm {flag}")
