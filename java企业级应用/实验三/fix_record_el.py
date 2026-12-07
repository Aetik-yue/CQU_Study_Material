# -*- coding: utf-8 -*-
"""①select/my.jsp 的 record 属性改 accessor 语法 ②全扫所有 EL 引用 record 类型属性处。
SelectDao.SelectRow 是 record：EL 必须用 r.sno() 形式（Tomcat EL 不识别 record 无 get 前缀访问器）。"""
import pathlib
import re

views = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\WEB-INF\views")

# select/my.jsp：myRows 是 SelectRow 列表，用 r.className / r.classId
p = views / "select" / "my.jsp"
t = p.read_text(encoding="utf-8")
pairs = [
    ("${r.className}", "${r.className()}"),
    ("${r.classId}", "${r.classId()}"),
    ("${r.studentName}", "${r.studentName()}"),
    ("${r.sno}", "${r.sno()}"),
]
n = 0
for old, new in pairs:
    if old in t:
        t = t.replace(old, new)
        n += 1
p.write_text(t, encoding="utf-8")
print(f"select/my.jsp: {n} replacements")

# class/detail.jsp 里 className 引用（clazz 是 ClassRoom 实体，有 getter 不用改；确认无 record 变量）
# 全扫剩余疑似 record 属性（className/classId 出现在 forEach var=r 上下文）
for jsp in sorted(views.rglob("*.jsp")):
    text = jsp.read_text(encoding="utf-8")
    rel = jsp.relative_to(views)
    # 查找引用了 record 的残留（r.className / myRows.className 等，无括号）
    for m in re.finditer(r"\$\{(r|row|my)\.(className|classId|studentName|sno|adminClass|scoreId)}", text):
        print(f"SUSPECT record prop no-call: {rel}: ${{{m.group(0)[2:-1]}}}")
print("record scan done")
