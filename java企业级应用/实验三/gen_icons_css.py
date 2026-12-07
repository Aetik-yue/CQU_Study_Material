# -*- coding: utf-8 -*-
"""从官方 tabler-icons.min.css 提取项目用到的图标规则，
生成指向全量 woff2 的精简 tabler-icons-local.css（替换 48 个分类字体方案）。"""
import pathlib
import re

lib = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\static\lib")
css = (lib / "tabler-icons.min.css").read_text(encoding="utf-8")

# 项目 JSP 中用到的图标名（含余量，便于后续微调页面）
names = [
    "graduation-cap", "dashboard", "users-group", "user-star", "book", "school",
    "edit", "chart-pie", "alert-triangle", "certificate", "list-check",
    "id-badge", "shield", "shield-lock", "shield-check", "key", "server",
    "history", "loader-quarter", "activity", "bell", "moon-stars", "logout",
    "chevron-right", "circle-check", "alert-circle", "user", "lock", "cookie",
    "login-2", "brand-cpp", "point", "wifi", "pencil", "chart-line", "chart-bar",
    "users", "search", "plus", "trash", "download", "upload", "settings",
    "refresh", "eye", "x", "check", "arrow-right", "arrow-left", "calendar",
    "filter", "external-link", "clipboard-list", "file-text", "printer",
    "device-desktop", "clock", "info-circle", "target", "trophy", "wand",
]

# 基类样式（官方 .ti 定义）
base_rules = re.findall(r"\.ti(?:,[^{]*)?\{[^}]*font-family[^}]*\}", css)
# 逐个图标提取 content
icon_rules = []
missing = []
for n in names:
    m = re.search(r"\.ti-%s:before\{content:\"(\\[0-9a-f]+)\"\}" % re.escape(n), css)
    if m:
        icon_rules.append(f'.ti-{n}:before{{content:"{m.group(1)}"}}')
    else:
        missing.append(n)

local_css = f"""/* tabler-icons 精简本地版（自动生成）：全量 woff2 + 项目所需 {len(icon_rules)} 个图标 */
@font-face {{
  font-family: "tabler-icons";
  font-style: normal;
  font-weight: 400;
  font-display: block;
  src: url("fonts/tabler-icons.woff2") format("woff2");
}}

.ti {{
  font-family: "tabler-icons" !important;
  speak: none;
  font-style: normal;
  font-weight: normal !important;
  font-variant: normal;
  text-transform: none;
  line-height: 1;
  display: inline-block;
  -webkit-font-smoothing: antialiased;
  -moz-osx-font-smoothing: grayscale;
}}

""" + "\n".join(icon_rules) + "\n"

out = lib / "tabler-icons-local.css"
out.write_text(local_css, encoding="utf-8")
print(f"generated: {out}  icons={len(icon_rules)}  missing={missing}")
