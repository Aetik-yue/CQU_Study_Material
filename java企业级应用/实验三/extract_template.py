# -*- coding: utf-8 -*-
"""提取实验三模板的段落与表格文本（含样式信息，便于判断标题层级）。"""
import sys
import docx
from docx.document import Document as _Doc
from docx.oxml.ns import qn
from docx.table import Table
from docx.text.paragraph import Paragraph


def iter_block_items(parent):
    parent_elm = parent.element.body
    for child in parent_elm.iterchildren():
        if child.tag == qn('w:p'):
            yield Paragraph(child, parent)
        elif child.tag == qn('w:tbl'):
            yield Table(child, parent)


def main(path, out_path):
    d = docx.Document(path)
    lines = []
    ti = 0
    for block in iter_block_items(d):
        if isinstance(block, Paragraph):
            t = block.text.strip()
            if t:
                style = block.style.name if block.style else ''
                lines.append(f"[{style}] {t}")
        else:
            ti += 1
            lines.append(f"===== TABLE {ti} =====")
            for row in block.rows:
                cells = [c.text.strip().replace('\n', ' ⏎ ') for c in row.cells]
                lines.append(" | ".join(cells))
    with open(out_path, 'w', encoding='utf-8') as f:
        f.write("\n".join(lines))
    print(f"written: {out_path}, blocks: {len(lines)}")


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
