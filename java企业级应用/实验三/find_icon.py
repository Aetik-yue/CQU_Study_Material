# -*- coding: utf-8 -*-
"""查 graduation-cap 在官方 css 里的真实定义。"""
import pathlib
import re

lib = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\static\lib")
css = (lib / "tabler-icons.min.css").read_text(encoding="utf-8")
i = css.find("graduation-cap")
print("found at:", i)
if i >= 0:
    print(css[max(0, i - 100):i + 140])
