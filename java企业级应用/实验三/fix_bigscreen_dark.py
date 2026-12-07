# -*- coding: utf-8 -*-
"""大屏页整页深色覆盖（浅色主题下也保持深空观感）。"""
import pathlib

p = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\WEB-INF\views\stats\bigscreen.jsp")
t = p.read_text(encoding="utf-8")

anchor = '<jsp:include page="../common/header.jsp">\n    <jsp:param name="title" value="班级对比大屏"/>\n</jsp:include>'
style = anchor + '''

<style>
    /* 大屏专属：整页深空背景（覆盖浅色主题） */
    body.wg-layout, .wg-main { background: #0b1220 !important; }
    .wg-topbar {
        background: rgba(13, 20, 34, .92) !important;
        border-color: #1e293b !important;
        color: #e2e8f0;
    }
    .wg-topbar .fw-semibold { color: #e2e8f0 !important; }
    .wg-topbar .small { color: #94a3b8 !important; }
    .wg-topbar .wg-avatar { box-shadow: 0 0 0 2px #1e293b; }
    .wg-topbar .wg-icon-btn { background: #1b2537; border-color: #2b3a55; color: #94a3b8; }
    footer { color: #475569 !important; }
</style>'''

if anchor in t and '<style>' not in t:
    t = t.replace(anchor, style)
    p.write_text(t, encoding="utf-8")
    print("bigscreen dark style added")
else:
    print("anchor not found or already styled")
