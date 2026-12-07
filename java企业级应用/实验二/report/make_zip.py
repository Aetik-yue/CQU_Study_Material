# -*- coding: utf-8 -*-
"""打包源代码 zip（排除构建产物、日志、导出、运行数据与临时测试输出）。"""
import io
import os
import sys
import zipfile

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
SRC_DIR = os.path.join(ROOT, "rbac-cli")
OUT = os.path.join(ROOT, "20240395严浩睿2-基于命令行的权限管理系统.zip")

EXCLUDE_DIRS = {"target", "logs", "export", "data", ".idea", ".git", ".vscode", "__pycache__"}
EXCLUDE_PREFIXES = (
    "test/reg_", "test/_cap", "test/_tmp", "test/tmp_", "test/cap_",
    "test/_success_lines",
)
EXCLUDE_SUFFIXES = (".class", ".jar", ".log", ".pyc")


def main():
    count = 0
    total = 0
    with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED) as z:
        for dirpath, dirnames, filenames in os.walk(SRC_DIR):
            dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIRS]
            for name in filenames:
                full = os.path.join(dirpath, name)
                rel = os.path.relpath(full, SRC_DIR).replace("\\", "/")
                if rel.startswith(EXCLUDE_PREFIXES):
                    continue
                if rel.endswith(EXCLUDE_SUFFIXES):
                    continue
                z.write(full, "rbac-cli/" + rel)
                count += 1
                total += os.path.getsize(full)
    print("已生成:", OUT)
    print("文件数:", count, "原始大小:", total // 1024, "KB", "zip 大小:", os.path.getsize(OUT) // 1024, "KB")


if __name__ == "__main__":
    main()
