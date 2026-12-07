# -*- coding: utf-8 -*-
"""去 BOM + 重新生成 PlantUML（一条龙，避免 cmd 组合命令的转义坑）。"""
import pathlib
import subprocess
import sys

base = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\docs\diagrams")
jar = r"E:\严浩睿的珍藏学习资料\java企业级应用\tools\plantuml.jar"

for p in sorted(base.glob("*.puml")):
    b = p.read_bytes()
    if b.startswith(b"\xef\xbb\xbf"):
        p.write_bytes(b[3:])
        print("bom cleaned:", p.name)

r = subprocess.run(["java", "-jar", jar, "-tpng", "-charset", "UTF-8", "*.puml"],
                   cwd=base, capture_output=True, text=True, timeout=280)
print("stdout:", r.stdout.strip())
print("stderr:", r.stderr.strip()[:500])
print("exit:", r.returncode)

for png in sorted(base.glob("*.png")):
    print(f"{png.name}: {png.stat().st_size//1024} KB")
