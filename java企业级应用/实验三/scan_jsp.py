# -*- coding: utf-8 -*-
"""全量排查 JSP：①用了 fn: 却没导 fn taglib ②include ../common/header 相对路径深度。
rbac/user/list.jsp 位于 views/rbac/user/，../common/ 解析为 views/rbac/common/（错）
正确路径应为 ../../common/header.jsp（解析为 views/common/）。"""
import pathlib
import re

views = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\WEB-INF\views")

for p in sorted(views.rglob("*.jsp")):
    t = p.read_text(encoding="utf-8")
    has_fn = 'prefix="fn"' in t
    uses_fn = bool(re.search(r"\$\{fn:", t))
    depth = len(p.parent.relative_to(views).parts)  # 0=views 根, 1=一级目录, 2=二级
    incs = re.findall(r'include page="([^"]+)"', t)
    bad_inc = []
    for inc in incs:
        if inc.startswith("../"):
            # 计算解析后的目录深度：parent 深度 -1（..）+ inc 相对
            resolved = (p.parent / inc).resolve()
            ok = str(resolved).startswith(str(views.resolve()))
            if not ok:
                bad_inc.append(inc)
    flags = []
    if uses_fn and not has_fn:
        flags.append("MISSING_FN_TAGLIB")
    if bad_inc:
        flags.append(f"BAD_INCLUDE {bad_inc}")
    if flags:
        rel = p.relative_to(views)
        print(f"{rel} (depth={depth}): {'; '.join(flags)}")
print("scan done")
