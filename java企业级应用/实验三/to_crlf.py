# -*- coding: utf-8 -*-
"""把 webgrade 的三个 bat 转成 CRLF 行尾（Windows bat 的坑）。"""
import pathlib

base = pathlib.Path(sys_base := r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade")
for name in ["build.bat", "run.bat", "stop.bat"]:
    p = base / name
    text = p.read_text(encoding="utf-8").replace("\r\n", "\n").replace("\n", "\r\n")
    p.write_bytes(text.encode("ascii"))
    print("CRLF+ASCII ok:", name)
