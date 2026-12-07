# -*- coding: utf-8 -*-
"""1) graduation-cap -> school；2) 全部页面 tabler-icons.min.css -> tabler-icons-local.css（UTF-8 无 BOM）。"""
import pathlib

views = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\WEB-INF\views")

pages = [
    "common/header.jsp", "auth/login.jsp",
    "error/403.jsp", "error/404.jsp", "error/500.jsp", "error/notready.jsp",
]
for rel in pages:
    p = views / rel
    t = p.read_text(encoding="utf-8")
    orig = t
    t = t.replace("tabler-icons.min.css", "tabler-icons-local.css")
    t = t.replace("ti-graduation-cap", "ti-school")
    if t != orig:
        p.write_text(t, encoding="utf-8")
        print("updated:", rel)
    else:
        print("unchanged:", rel)
