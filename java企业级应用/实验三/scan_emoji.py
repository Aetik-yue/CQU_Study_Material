# -*- coding: utf-8 -*-
"""扫描 views 下 JSP 残留 emoji 字符（评审：emoji 与 tabler 线性图标双体系）。"""
import pathlib
import re
import sys

v = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\WEB-INF\views")
pat = re.compile(r"[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B00-\u2BFF\uFE0F]")

total = 0
for p in sorted(v.rglob("*.jsp")):
    t = p.read_text(encoding="utf-8")
    ms = pat.findall(t)
    if ms:
        total += len(ms)
        uniq = " ".join(sorted(set(ms)))
        print(str(p.relative_to(v)), len(ms), "[" + uniq + "]")
print("total emoji chars:", total)
