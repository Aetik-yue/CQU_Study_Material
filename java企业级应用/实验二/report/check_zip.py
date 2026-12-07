# -*- coding: utf-8 -*-
import os
import shutil
import zipfile

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
ZIP = os.path.join(ROOT, "20240395严浩睿2-基于命令行的权限管理系统.zip")
OUT = os.path.join(BASE, "zip_check")
if os.path.exists(OUT):
    shutil.rmtree(OUT)
zipfile.ZipFile(ZIP).extractall(OUT)
print("extracted:", OUT)
