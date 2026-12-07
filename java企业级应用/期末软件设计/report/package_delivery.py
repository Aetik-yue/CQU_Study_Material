# -*- coding: utf-8 -*-
"""打包交付源码压缩包：排除 target/node_modules/dist/logs/.idea/.git 及报告构建临时产物。"""
import io
import os
import sys
import zipfile

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
OUT_ZIP = os.path.join(ROOT, '20240395严浩睿-期末-基于SpringCloud微服务架构的学生成绩管理系统.zip')

EXCLUDE_DIRS = {
    'target', 'node_modules', 'dist', 'logs', '.idea', '.git', '.mvn',
    '__pycache__', 'report', 'pages', '.vscode',
}
EXCLUDE_EXTS = {'.zip', '.docx', '.doc', '.pdf', '.log', '.pid'}
INCLUDE_ROOT_FILES = {'README.md', 'plan.md'}
INCLUDE_ROOT_DIRS = {'gradecloud', 'gradecloud-ui', 'sql'}

if os.path.exists(OUT_ZIP):
    os.remove(OUT_ZIP)

count = 0
with zipfile.ZipFile(OUT_ZIP, 'w', compression=zipfile.ZIP_DEFLATED) as zf:
    for fname in sorted(INCLUDE_ROOT_FILES):
        fpath = os.path.join(ROOT, fname)
        if os.path.isfile(fpath):
            zf.write(fpath, arcname=fname)
            count += 1

    for dname in sorted(INCLUDE_ROOT_DIRS):
        dpath = os.path.join(ROOT, dname)
        if not os.path.isdir(dpath):
            continue
        for cur, dirs, files in os.walk(dpath):
            dirs[:] = sorted(d for d in dirs if d not in EXCLUDE_DIRS)
            for fn in sorted(files):
                _, ext = os.path.splitext(fn)
                if ext.lower() in EXCLUDE_EXTS:
                    continue
                full = os.path.join(cur, fn)
                rel = os.path.relpath(full, ROOT).replace('\\', '/')
                zf.write(full, arcname=rel)
                count += 1

print('源码压缩包已生成:', OUT_ZIP)
print('归档文件数:', count, '大小(KB):', os.path.getsize(OUT_ZIP) // 1024)
