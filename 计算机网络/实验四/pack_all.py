from pathlib import Path
import zipfile

base = Path(r'E:\严浩睿的珍藏学习资料\计算机网络\实验四')
out = base / '实验四-两个选题-严浩睿.zip'
root = Path('实验四-两个选题-严浩睿')
items = [
    (base / '计算机网络实验报告4-严浩睿.docx', root / '报告' / '计算机网络实验报告4-严浩睿-共享白板系统.docx'),
    (base / '计算机网络实验报告4-严浩睿.pdf', root / '报告' / '计算机网络实验报告4-严浩睿-共享白板系统.pdf'),
    (base / '计算机网络实验报告4-严浩睿-多人聊天系统.docx', root / '报告' / '计算机网络实验报告4-严浩睿-多人聊天系统.docx'),
    (base / '计算机网络实验报告4-严浩睿-多人聊天系统.pdf', root / '报告' / '计算机网络实验报告4-严浩睿-多人聊天系统.pdf'),
]
for src, name in [('shared-whiteboard', '01-共享白板系统'), ('multi-chat', '02-多人聊天系统')]:
    project = base / src
    for f in project.rglob('*'):
        if f.is_file() and 'target' not in f.parts and 'received-files' not in f.parts:
            items.append((f, root / name / f.relative_to(project)))
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as z:
    for f, name in items:
        z.write(f, name)
print(out, out.stat().st_size, 'files', len(items))
