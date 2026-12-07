# -*- coding: utf-8 -*-
"""打印三个出错 puml 的错误行上下文。"""
import pathlib

base = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\docs\diagrams")
targets = [("01-func-org.puml", [9, 12]), ("03-class-model.puml", [80, 86]), ("04-class-web.puml", [16, 22])]
for name, (a, b) in targets:
    lines = (base / name).read_text(encoding="utf-8").splitlines()
    print(f"===== {name} lines {a}-{b} =====")
    for i in range(a - 1, min(b, len(lines))):
        print(f"{i+1}: {lines[i]}")
