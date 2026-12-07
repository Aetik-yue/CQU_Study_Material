# -*- coding: utf-8 -*-
"""裁掉控制台截图底部空白（窗口高度固定 977px，内容仅占上部）。"""
from PIL import Image
import os

D = r"E:\严浩睿的珍藏学习资料\java企业级应用\实验二\report\figs\live"

# 内容底边像素（目检确定），保留 24px 边距
CROPS = {
    "live_28_regression.png": 900,
    "live_29_mysql.png": 655,
}
for name, bottom in CROPS.items():
    p = os.path.join(D, name)
    im = Image.open(p)
    if im.size[1] <= bottom:
        print("skip", name, im.size)
        continue
    im.crop((0, 0, im.size[0], bottom)).save(p)
    print("crop", name, "->", (im.size[0], bottom))
