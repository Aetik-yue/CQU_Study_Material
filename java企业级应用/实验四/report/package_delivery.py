# -*- coding: utf-8 -*-
"""实验四源码交付包打包（M9.2 约定，M11 扩展文档资产）：
- 包含 gradeboot/ + gradeboot-ui/ + report/ + design-concepts/ + 根 README/plan/implement/ui-beautify；
- 排除构建产物 target/node_modules/dist/后端 static、日志、IDE、report/pages 与 PDF 预览；
- zip 内保持实验四根下的相对目录；报告 docx 与 MP4 按课程要求单独提交，不入源码包。
运行：python package_delivery.py
"""
import io
import os
import sys
import zipfile
from pathlib import Path

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

BASE = Path(r'E:\严浩睿的珍藏学习资料\java企业级应用\实验四')
OUT = BASE / '20240395严浩睿4-基于SpringBoot的前后端分离学生成绩管理系统.zip'

INCLUDE_DIRS = ['gradeboot', 'gradeboot-ui', 'report', 'design-concepts']
INCLUDE_FILES = ['README.md', 'plan.md', 'implement.md', 'ui-beautify.md']
EXCLUDE_DIR_NAMES = {'target', 'node_modules', 'dist', 'logs', '.idea', '.git', '__pycache__', 'pages'}
EXCLUDE_REL_PREFIXES = {
    Path('gradeboot/src/main/resources/static'),
}
EXCLUDE_FILE_SUFFIXES = {'.pyc', '.pyo', '.iml', '.log'}
EXCLUDE_FILE_NAMES = {'report_preview.pdf'}


def is_excluded(path: Path) -> bool:
    rel = path.relative_to(BASE)
    if any(part in EXCLUDE_DIR_NAMES for part in rel.parts):
        return True
    if any(rel == prefix or prefix in rel.parents for prefix in EXCLUDE_REL_PREFIXES):
        return True
    if path.suffix.lower() in EXCLUDE_FILE_SUFFIXES:
        return True
    if path.name in EXCLUDE_FILE_NAMES:
        return True
    return False


def collect_files() -> list[Path]:
    files: list[Path] = []
    for name in INCLUDE_FILES:
        p = BASE / name
        if p.is_file():
            files.append(p)
    for name in INCLUDE_DIRS:
        root = BASE / name
        if not root.exists():
            continue
        for dirpath, dirnames, filenames in os.walk(root):
            dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIR_NAMES]
            for filename in filenames:
                p = Path(dirpath) / filename
                if not is_excluded(p):
                    files.append(p)
    return sorted(set(files), key=lambda p: p.relative_to(BASE).as_posix())


def main() -> int:
    if OUT.exists():
        print('[package] removing old zip:', OUT.name, OUT.stat().st_size, 'bytes')
        OUT.unlink()
    files = collect_files()
    print('[package] files selected:', len(files))
    with zipfile.ZipFile(OUT, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
        for p in files:
            rel = p.relative_to(BASE).as_posix()
            zf.write(p, rel)
    print('[package] wrote:', OUT, '%.2f MB' % (OUT.stat().st_size / 1024 / 1024))

    # ---- 交付校验：CRC + 关键文件 + 排除项 ----
    with zipfile.ZipFile(OUT, 'r') as zf:
        bad = zf.testzip()
        if bad:
            print('[package] CRC FAILED at:', bad)
            return 1
        names = zf.namelist()
        required = [
            'README.md', 'plan.md', 'implement.md', 'ui-beautify.md',
            'gradeboot/pom.xml', 'gradeboot/build.bat', 'gradeboot/run.bat',
            'gradeboot/src/main/java/com/cqu/gradeboot/GradeBootApplication.java',
            'gradeboot/test/run-all-tests.bat',
            'gradeboot-ui/package.json', 'gradeboot-ui/package-lock.json',
            'gradeboot-ui/src/main.js', 'gradeboot-ui/src/styles/index.css',
            'gradeboot-ui/src/views/login/index.vue',
            'design-concepts/concept-c.html', 'design-concepts/concept-c.png',
            'report/gen_report4.py', 'report/shots.py', 'report/verify_report.py',
            'report/figs/screens/s01_login.png',
        ]
        missing = [n for n in required if n not in names]
        if missing:
            print('[package] MISSING required files:', missing)
            return 1
        forbidden = [n for n in names if any(
            part in EXCLUDE_DIR_NAMES for part in Path(n).parts
        ) or Path(n).suffix.lower() in EXCLUDE_FILE_SUFFIXES or Path(n).name in EXCLUDE_FILE_NAMES]
        if forbidden:
            print('[package] FORBIDDEN entries found:', forbidden[:10])
            return 1
        print('[package] VERIFY PASS: CRC ok, %d required files present, no build/temp artifacts' % len(required))
        print('[package] entries:', len(names))
        for name in names[:8]:
            print('  ', name)
        print('   ...')
    return 0


if __name__ == '__main__':
    sys.exit(main())
