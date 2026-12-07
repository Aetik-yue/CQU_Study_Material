# -*- coding: utf-8 -*-
import io
import os

p = os.path.join(os.path.dirname(os.path.abspath(__file__)), "report_content2.py")
with io.open(p, encoding="utf-8") as f:
    c = f.read()
c = c.replace("&gt;", ">").replace("&lt;", "<")
with io.open(p, "w", encoding="utf-8", newline="\n") as f:
    f.write(c)
print("fixed:", c.count("&gt;"), c.count("&lt;"))
