# -*- coding: utf-8 -*-
"""清理指定 Java 文件的 UTF-8 BOM（PowerShell Set-Content 的坑）。"""
import pathlib
import sys

names = ['StudentServlet.java', 'TeacherServlet.java', 'CourseServlet.java', 'ClassServlet.java']
base = pathlib.Path(sys.argv[1])
for name in names:
    p = base / name
    b = p.read_bytes()
    if b.startswith(b'\xef\xbb\xbf'):
        p.write_bytes(b[3:])
        print('BOM removed:', name)
    else:
        print('clean:', name)
