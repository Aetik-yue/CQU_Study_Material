# -*- coding: utf-8 -*-
"""check 11 补丁 2：补回 BPOLL_FILE 定义 + BPG 未定义防御（见 M11 实测两个报错）。"""
import io
import sys

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

PATH = r'E:\严浩睿的珍藏学习资料\java企业级应用\实验四\gradeboot\test\smoke-import.bat'

raw = io.open(PATH, 'rb').read().decode('ascii')
lines = raw.split('\r\n')

out = []
i = 0
patched_bp = False
patched_guard = False
while i < len(lines):
    line = lines[i]
    out.append(line)
    # 1) :bulksubmit 前补 BPOLL_FILE 定义（原 454 行的定义被补丁 1 的整块替换删掉）
    if (not patched_bp) and line.startswith(':bulksubmit'):
        out.append('set "BPOLL_FILE=%TEMP%\\gradeboot_import_bulk.json"')
        patched_bp = True
    # 2) BPG 未定义防御：展开成 "if GEQ 90" 会语法终止整个批处理（"此时不应有 90"）
    if line.strip() == 'if %BPG% GEQ 90 goto bulkmiss':
        out.append('if not defined BPG goto bulkmiss')
        patched_guard = True
    i += 1

assert patched_bp and patched_guard, (patched_bp, patched_guard)
io.open(PATH, 'wb').write('\r\n'.join(out).encode('ascii'))
print('patched: BPOLL_FILE restored, BPG guard added, total %d lines' % len(out))
