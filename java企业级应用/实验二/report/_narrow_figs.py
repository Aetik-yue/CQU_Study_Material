# -*- coding: utf-8 -*-
"""实拍截图 FIG 宽度统一 13.0cm（chart 保持不变）。"""
import io
import re

PATH = "report_content2.py"
src = io.open(PATH, encoding="utf-8").read()


def fix(m):
    name, cap, width = m.group(1), m.group(2), m.group(3)
    if name.startswith("live_"):
        return f"[[FIG {name}|{cap}|13.0]]"
    return m.group(0)


new = re.sub(r"\[\[FIG ([^|]+)\|(图 [^|]+)\|([\d.]+)\]\]", fix, src)
io.open(PATH, "w", encoding="utf-8", newline="").write(new)
print("live FIG 宽度已改为 13.0")
