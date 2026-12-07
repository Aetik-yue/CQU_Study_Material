# -*- coding: utf-8 -*-
"""第 1 轮 UI 修复复查：BOM / fn 标签 / include 路径 / HTML 标签配对（针对本轮改动文件）。
   参考 verify_jsp.py 的既有校验面，另加 div/table 等结构标签配对粗检。"""
import pathlib
import re
import sys

webapp = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp")
views = webapp / "WEB-INF" / "views"
files = [
    "my/score.jsp", "dashboard/index.jsp", "stats/bigscreen.jsp", "stats/class.jsp",
    "admin/metrics.jsp", "score/edit.jsp", "score/list.jsp", "score/import.jsp",
    "select/my.jsp", "auth/login.jsp",
    "rbac/role/list.jsp", "rbac/user/list.jsp", "rbac/audit/list.jsp",
    "rbac/task/list.jsp", "rbac/perm/list.jsp", "rbac/res/list.jsp",
    "student/list.jsp", "profile/index.jsp", "notifications/list.jsp",
    "warnings/list.jsp", "class/detail.jsp", "class/list.jsp",
    "course/list.jsp", "teacher/list.jsp",
]

bad = 0

def err(rel, msg):
    global bad
    bad += 1
    print("PROBLEM %s: %s" % (rel, msg))

for rel in files:
    p = views / rel
    b = p.read_bytes()
    if b.startswith(b"\xef\xbb\xbf"):
        err(rel, "BOM present")
    text = b.decode("utf-8")
    # 1) fn 标签声明
    if re.search(r"\$\{fn:", text) and 'prefix="fn"' not in text:
        err(rel, "uses fn: but taglib missing")
    # 2) include 目标存在
    for m in re.finditer(r'<jsp:include page="([^"]+)"', text):
        if not (p.parent / m.group(1)).resolve().exists():
            err(rel, "broken include -> " + m.group(1))
    # 3) 去 JSP 注释/EL/脚本后，粗检结构标签配对
    t = re.sub(r"<%--[\s\S]*?--%>", "", text)
    t = re.sub(r"<script[\s\S]*?</script>", "", t, flags=re.I)
    t = re.sub(r"<style[\s\S]*?</style>", "", t, flags=re.I)
    for tag in ("div", "table", "thead", "tbody", "tr", "td", "th", "span", "ul", "li", "form", "select", "button", "a", "section", "main", "header"):
        open_n = len(re.findall(r"<%s(?=[\s>])" % tag, t, flags=re.I))
        close_n = len(re.findall(r"</%s>" % tag, t, flags=re.I))
        # 自闭合(仅 a/select/button 不可能自闭合)；td/th 允许省略闭合的场景在本项目未用
        if open_n != close_n:
            err(rel, "<%s> open=%d close=%d" % (tag, open_n, close_n))

print("JSP problems:", bad)
sys.exit(0 if bad == 0 else 1)
