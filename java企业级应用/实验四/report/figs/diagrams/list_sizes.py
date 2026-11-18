# -*- coding: utf-8 -*-
"""列出 diagrams 目录 PNG 尺寸（多行 python -c 会静默失败，统一文件方式）。"""
import io
import os
import sys

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')
from PIL import Image

BASE = os.path.dirname(os.path.abspath(__file__))
for f in sorted(os.listdir(BASE)):
    if f.endswith('.png'):
        p = os.path.join(BASE, f)
        im = Image.open(p)
        print(f, im.size, os.path.getsize(p) // 1024, 'KB')
