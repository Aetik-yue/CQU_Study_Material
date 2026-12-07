# -*- coding: utf-8 -*-
"""从应用日志提取最近的异常根因行。"""
import pathlib
import re

log = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\tools\apache-tomcat-10.1.61\logs\webgrade-app.log")
lines = log.read_text(encoding="utf-8", errors="replace").splitlines()
# 找最近一段：异常头（ERROR/com.cqu/Servlet.service throw/Caused by）
out = []
for i, ln in enumerate(lines):
    if ("ERROR" in ln or "Caused by" in ln or "异常" in ln or "Exception" in ln and "at " not in ln):
        out.append(f"{i}: {ln[:220]}")
print("\n".join(out[-25:]))
