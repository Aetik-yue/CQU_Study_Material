# -*- coding: utf-8 -*-
"""实验三 源代码打包：webgrade 项目（含 UML 设计图），排除构建产物、日志与 IDE 文件。"""
import io
import os
import sys
import zipfile

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

BASE = os.path.dirname(os.path.abspath(__file__))          # 实验三/report
ROOT = os.path.dirname(BASE)                              # 实验三
SRC_DIR = os.path.join(ROOT, "webgrade")
OUT = os.path.join(ROOT, "20240395严浩睿3-基于RBAC的学生成绩管理系统.zip")

EXCLUDE_DIRS = {"target", "logs", ".idea", ".git", ".vscode", "__pycache__", "node_modules"}
EXCLUDE_SUFFIXES = (".class", ".log", ".pyc", ".war", ".zip", ".iml")
EXCLUDE_FILES = {"build.log", "compile.log", "deps.log"}


def main():
    if os.path.exists(OUT):
        os.remove(OUT)
    count = 0
    total = 0
    with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED) as z:
        for dirpath, dirnames, filenames in os.walk(SRC_DIR):
            dirnames[:] = sorted(d for d in dirnames if d not in EXCLUDE_DIRS)
            for name in sorted(filenames):
                full = os.path.join(dirpath, name)
                rel = os.path.relpath(full, SRC_DIR).replace("\\", "/")
                if name in EXCLUDE_FILES:
                    continue
                if rel.endswith(EXCLUDE_SUFFIXES):
                    continue
                z.write(full, "webgrade/" + rel)
                count += 1
                total += os.path.getsize(full)
    size = os.path.getsize(OUT)
    print("已生成:", OUT)
    print("文件数: %d  原始: %.1f MB  zip: %.2f MB" % (count, total / 1048576, size / 1048576))

    # 清单核对：确认关键文件在内、构建产物不在内
    with zipfile.ZipFile(OUT) as z:
        names = z.namelist()
    must = ["webgrade/pom.xml", "webgrade/README.md", "webgrade/src/main/webapp/WEB-INF/web.xml",
            "webgrade/src/main/resources/sql/schema.sql", "webgrade/src/main/resources/db.properties",
            "webgrade/docs/diagrams/03-class-model.puml", "webgrade/docs/diagrams/05-er.png"]
    missing = [m for m in must if m not in names]
    bad = [n for n in names if "/target/" in n or n.endswith((".class", ".log", ".war"))]
    java = len([n for n in names if n.endswith(".java")])
    jsp = len([n for n in names if n.endswith(".jsp")])
    png = len([n for n in names if n.endswith(".png")])
    print("Java 文件: %d  JSP: %d  图片: %d" % (java, jsp, png))
    if missing:
        print("[FAIL] 缺少关键文件:", missing)
        sys.exit(1)
    if bad:
        print("[FAIL] 混入构建产物:", bad[:5])
        sys.exit(1)
    print("[OK] 清单核对通过：关键文件齐全，无 target/class/log/war")


if __name__ == "__main__":
    main()
