# -*- coding: utf-8 -*-
"""错误页换 Tabler + 仪表盘指标卡加图标（UTF-8 无 BOM）。"""
import pathlib

views = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\WEB-INF\views")

# 1) 错误页：bootstrap.min.css -> tabler.min.css + icons
err_pages = ["error/403.jsp", "error/404.jsp", "error/500.jsp", "error/notready.jsp"]
for rel in err_pages:
    p = views / rel
    t = p.read_text(encoding="utf-8")
    t = t.replace('bootstrap.min.css', 'tabler.min.css')
    if 'tabler-icons.min.css' not in t:
        t = t.replace('<link rel="stylesheet" href="${pageContext.request.contextPath}/static/css/app.css">',
                      '<link rel="stylesheet" href="${pageContext.request.contextPath}/static/lib/tabler-icons.min.css">\n    <link rel="stylesheet" href="${pageContext.request.contextPath}/static/css/app.css">')
    p.write_text(t, encoding="utf-8")
    print("css updated:", rel)

# 2) 仪表盘：每个指标卡插入 Tabler 图标
dash = views / "dashboard/index.jsp"
t = dash.read_text(encoding="utf-8")
icon_map = [
    ('<div class="wg-stat wg-blue"><div class="num">${cards.users}</div>',
     '<div class="wg-stat wg-blue"><i class="ti ti-users ico"></i><div class="num">${cards.users}</div>'),
    ('<div class="wg-stat wg-green"><div class="num">${cards.students}</div>',
     '<div class="wg-stat wg-green"><i class="ti ti-users-group ico"></i><div class="num">${cards.students}</div>'),
    ('<div class="wg-stat wg-orange"><div class="num">${cards.classes}</div>',
     '<div class="wg-stat wg-orange"><i class="ti ti-school ico"></i><div class="num">${cards.classes}</div>'),
    ('<div class="wg-stat wg-purple"><div class="num">${cards.online}</div>',
     '<div class="wg-stat wg-purple"><i class="ti ti-wifi ico"></i><div class="num">${cards.online}</div>'),
    ('<div class="wg-stat wg-blue"><div class="num">${cards.classes}</div>',
     '<div class="wg-stat wg-blue"><i class="ti ti-school ico"></i><div class="num">${cards.classes}</div>'),
    ('<div class="wg-stat wg-orange"><div class="num">${cards.draftClasses}</div>',
     '<div class="wg-stat wg-orange"><i class="ti ti-pencil ico"></i><div class="num">${cards.draftClasses}</div>'),
    ('<div class="wg-stat ${cards.warnings > 0 ? \'wg-red\' : \'wg-green\'}"><div class="num">${cards.warnings}</div>',
     '<div class="wg-stat ${cards.warnings > 0 ? \'wg-red\' : \'wg-green\'}"><i class="ti ti-alert-triangle ico"></i><div class="num">${cards.warnings}</div>'),
    ('<div class="wg-stat wg-purple"><div class="num">${cards.unread}</div>',
     '<div class="wg-stat wg-purple"><i class="ti ti-bell ico"></i><div class="num">${cards.unread}</div>'),
    ('<div class="wg-stat wg-blue"><div class="num">${cards.courses}</div>',
     '<div class="wg-stat wg-blue"><i class="ti ti-book ico"></i><div class="num">${cards.courses}</div>'),
    ('<div class="wg-stat wg-green"><div class="num">${cards.avg}</div>',
     '<div class="wg-stat wg-green"><i class="ti ti-chart-line ico"></i><div class="num">${cards.avg}</div>'),
]
n = 0
for old, new in icon_map:
    if old in t:
        t = t.replace(old, new)
        n += 1
dash.write_text(t, encoding="utf-8")
print(f"dashboard icons inserted: {n}")

# 3) 班级卡片 / 选课大厅悬浮上浮
for rel, old, new in [
    ("class/list.jsp", '<div class="card h-100 shadow-sm">', '<div class="card h-100 shadow-sm wg-hover-lift">'),
    ("score/list.jsp", '<div class="card h-100 shadow-sm">', '<div class="card h-100 shadow-sm wg-hover-lift">'),
    ("select/my.jsp", '<div class="card h-100">', '<div class="card h-100 wg-hover-lift">'),
]:
    p = views / rel
    t = p.read_text(encoding="utf-8")
    if old in t:
        p.write_text(t.replace(old, new), encoding="utf-8")
        print("hover-lift:", rel)
