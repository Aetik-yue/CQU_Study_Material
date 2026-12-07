# -*- coding: utf-8 -*-
"""深度扫描：①fn 缺失（含 nested include 传递导包检查）②include 相对路径解析目标是否存在。
注意：JSP 的 include 相对路径按【当前 JSP 所在目录】解析；嵌套 include 链需要逐层展开。
本脚本展开 include 链后验证每个文件真实存在。"""
import pathlib
import re

views = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\WEB-INF\views")


def expand(p: pathlib.Path, chain=(), seen=None):
    """递归展开 include，返回 (all_lines, errors)。"""
    if seen is None:
        seen = set()
    t = p.read_text(encoding="utf-8")
    lines = t.splitlines()
    errors = []
    rel = p.relative_to(views)
    for m in re.finditer(r'<jsp:include page="([^"]+)"', t):
        target = (p.parent / m.group(1)).resolve()
        if not target.exists():
            errors.append(f"{rel}: include '{m.group(1)}' -> 目标不存在 {target.relative_to(views) if str(target).startswith(str(views)) else target}")
        elif target not in seen:
            seen.add(target)
            sub_lines, sub_err = expand(target, chain + (m.group(1),), seen)
            errors.extend(sub_err)
    return lines, errors


print("== include 链检查 ==")
all_errors = []
for p in sorted(views.rglob("*.jsp")):
    _, errs = expand(p)
    all_errors.extend(errs)
for e in sorted(set(all_errors)):
    print(e)
if not all_errors:
    print("全部 include 路径 OK")

print("\n== fn: 使用与导包检查（含 include 链合并） ==")
for p in sorted(views.rglob("*.jsp")):
    # 合并自身 + 全部 include 目标的文本
    seen = {p}
    text = p.read_text(encoding="utf-8")
    stack = [p]
    while stack:
        cur = stack.pop()
        for m in re.finditer(r'<jsp:include page="([^"]+)"', cur.read_text(encoding="utf-8")):
            t = (cur.parent / m.group(1)).resolve()
            if t.exists() and t not in seen:
                seen.add(t)
                stack.append(t)
    merged = "\n".join(x.read_text(encoding="utf-8") for x in seen)
    if re.search(r"\$\{fn:", merged) and 'prefix="fn"' not in merged:
        print(f"{p.relative_to(views)}: 合并后仍缺 fn 导包")
print("scan done")
