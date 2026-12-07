# -*- coding: utf-8 -*-
"""全文图号重编号：按 FIG 标记出现顺序 1..N，正文引用同步映射。"""
import io
import re
import sys

sys.stdout.reconfigure(encoding="utf-8")
PATH = "report_content2.py"
src = io.open(PATH, encoding="utf-8").read()

figs = re.findall(r"\[\[FIG ([^|]+)\|图 (\d+)　", src)
print(f"FIG 标记 {len(figs)} 个")
old_nums = [int(n) for _, n in figs]
if len(set(old_nums)) != len(old_nums):
    raise SystemExit("旧图号有重复，先去重")

mapping = {old: new for new, old in enumerate(old_nums, 1)}

unmapped = []


def bump(m):
    n = int(m.group(1))
    if n in mapping:
        return f"图 {mapping[n]}"
    unmapped.append(n)
    return m.group(0)


new_src = re.sub(r"图 (\d+)", bump, src)
io.open(PATH, "w", encoding="utf-8", newline="").write(new_src)

for name, old in figs:
    print(f"图 {old:>2} -> 图 {mapping[int(old)]:>2}  {name}")
if unmapped:
    print("未映射的图号引用:", sorted(set(unmapped)))
else:
    print("正文引用全部映射成功")
