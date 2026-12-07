# -*- coding: utf-8 -*-
import sys
from docx import Document

sys.stdout.reconfigure(encoding="utf-8")
doc = Document(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验二\20240395严浩睿2-基于命令行的权限管理系统.docx")
tbl = doc.tables[0]._tbl
for child in tbl.tblPr.iterchildren():
    print(child.tag.split("}")[1], dict(child.attrib))
