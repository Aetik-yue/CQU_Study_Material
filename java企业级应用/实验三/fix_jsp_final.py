# -*- coding: utf-8 -*-
"""①去 BOM ②class/detail.jsp 补 fn ③复扫验证。"""
import pathlib

views = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\WEB-INF\views")

# 去 BOM
for p in views.rglob("*.jsp"):
    b = p.read_bytes()
    if b.startswith(b"\xef\xbb\xbf"):
        p.write_bytes(b[3:])
        print("bom removed:", p.relative_to(views))

# class/detail.jsp 补 fn
p = views / "class" / "detail.jsp"
t = p.read_text(encoding="utf-8")
if 'prefix="fn"' not in t:
    t = t.replace('prefix="c" uri="jakarta.tags.core" %>',
                  'prefix="c" uri="jakarta.tags.core" %>\n<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>')
    p.write_text(t, encoding="utf-8")
    print("fn added: class/detail.jsp")

# 复扫
import re
bad = 0
for p in views.rglob("*.jsp"):
    b = p.read_bytes()
    text = b.decode("utf-8")
    rel = p.relative_to(views)
    if re.search(r"\$\{fn:", text) and 'prefix="fn"' not in text:
        print(f"STILL MISSING fn: {rel}")
        bad += 1
    for m in re.finditer(r'<jsp:include page="([^"]+)"', text):
        target = (p.parent / m.group(1)).resolve()
        if not target.exists():
            print(f"BROKEN INCLUDE: {rel} -> {m.group(1)}")
            bad += 1
print("rescan done, problems:", bad)
