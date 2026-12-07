# -*- coding: utf-8 -*-
"""最终验证：去 BOM + 全量 include/fn 复扫（必须 0 问题）。"""
import pathlib
import re

views = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\WEB-INF\views")

for p in views.rglob("*.jsp"):
    b = p.read_bytes()
    if b.startswith(b"\xef\xbb\xbf"):
        p.write_bytes(b[3:])
        print("bom removed:", p.relative_to(views))

bad = 0
for p in views.rglob("*.jsp"):
    text = p.read_bytes().decode("utf-8")
    rel = p.relative_to(views)
    if re.search(r"\$\{fn:", text) and 'prefix="fn"' not in text:
        print(f"MISSING fn: {rel}")
        bad += 1
    for m in re.finditer(r'<jsp:include page="([^"]+)"', text):
        target = (p.parent / m.group(1)).resolve()
        if not target.exists():
            print(f"BROKEN include: {rel} -> {m.group(1)}")
            bad += 1
print("FINAL problems:", bad)
