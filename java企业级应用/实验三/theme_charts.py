# -*- coding: utf-8 -*-
"""图表页面应用 wg 主题 + 统一 Tabler 色板（UTF-8 无 BOM 写回）。"""
import pathlib

base = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\WEB-INF\views")

edits = {
    "stats/class.jsp": [
        ("echarts.init(document.getElementById('distChart'))",
         "echarts.init(document.getElementById('distChart'), 'wg')"),
        ("color: '#3b82f6'", "color: '#206bc4'"),
    ],
    "stats/bigscreen.jsp": [
        ("c1 = echarts.init(document.getElementById('c1'));",
         "c1 = echarts.init(document.getElementById('c1'), 'wg');"),
        ("c2 = echarts.init(document.getElementById('c2'));",
         "c2 = echarts.init(document.getElementById('c2'), 'wg');"),
        ("color: '#3b82f6'", "color: '#206bc4'"),
        ("color: '#10b981'", "color: '#2fb344'"),
        ("color: '#f59e0b'", "color: '#f76707'"),
        ('textStyle: { color: \'#94a3b8\' }', 'textStyle: { color: \'#94a3b8\' }'),
    ],
    "my/score.jsp": [
        ("const chart = echarts.init(document.getElementById('radarChart'));",
         "const chart = echarts.init(document.getElementById('radarChart'), 'wg');"),
        ("itemStyle: { color: '#3b82f6' }", "itemStyle: { color: '#206bc4' }"),
        ("itemStyle: { color: '#f59e0b' }", "itemStyle: { color: '#f76707' }"),
    ],
}

for rel, pairs in edits.items():
    p = base / rel
    text = p.read_text(encoding="utf-8")
    changed = 0
    for old, new in pairs:
        if old in text:
            text = text.replace(old, new)
            changed += 1
    p.write_text(text, encoding="utf-8")  # utf-8 无 BOM
    print(f"{rel}: {changed} replacements")
