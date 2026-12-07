# -*- coding: utf-8 -*-
"""task/list.jsp 顶部补 fn taglib（Edit 工具对该行锚点失败，改用脚本按行处理）。"""
import pathlib

p = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\WEB-INF\views\rbac\task\list.jsp")
lines = p.read_text(encoding="utf-8").splitlines(keepends=True)

if any('prefix="fn"' in ln for ln in lines):
    print("fn taglib already present")
else:
    for i, ln in enumerate(lines):
        if 'pageEncoding' in ln:
            eol = "\r\n" if ln.endswith("\r\n") else "\n"
            lines.insert(i + 1, '<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>' + eol)
            break
    p.write_text("".join(lines), encoding="utf-8")
    print("fn taglib inserted after pageEncoding line")
