# -*- coding: utf-8 -*-
"""清理 BOM 并使用 tools/plantuml.jar 批量渲染实验五全部 8 张 UML 图。"""
import pathlib
import subprocess
import sys

sys.stdout.reconfigure(encoding='utf-8', errors='replace')

base = pathlib.Path(__file__).resolve().parent / 'figs' / 'diagrams'
jar = pathlib.Path(__file__).resolve().parents[2] / 'tools' / 'plantuml.jar'

# 清理旧的 matplotlib PNG（若存在）
for old in ('03-crawler-flow.png', '04-er-diagram.png'):
    f = base / old
    if f.exists():
        f.unlink()

pumls = sorted(p for p in base.glob('*.puml') if p.name != 'style.puml')
for p in [base / 'style.puml', *pumls]:
    b = p.read_bytes()
    if b.startswith(b'\xef\xbb\xbf'):
        p.write_bytes(b[3:])
        print('BOM cleaned:', p.name)

cmd = ['java', '-jar', str(jar), '-tpng', '-charset', 'UTF-8'] + [p.name for p in pumls]
r = subprocess.run(cmd, cwd=base, capture_output=True, text=True, timeout=180)
print('exit:', r.returncode)
if r.stdout.strip():
    print('stdout:', r.stdout.strip())
if r.stderr.strip():
    print('stderr:', r.stderr.strip()[:600])

from PIL import Image
for png in sorted(base.glob('*.png')):
    w, h = Image.open(png).size
    print(f'  {png.name}: {w}x{h} px ({png.stat().st_size // 1024} KB)')
if r.returncode != 0:
    sys.exit(r.returncode)
