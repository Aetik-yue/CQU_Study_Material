# -*- coding: utf-8 -*-
"""JSP 中 JS 模板字符串的 ${} 会被 EL 吞掉 —— 改为 + 拼接（UTF-8 无 BOM）。"""
import pathlib

views = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\WEB-INF\views")

# ---------- stats/class.jsp：卡片渲染改 + 拼接 ----------
p = views / "stats/class.jsp"
t = p.read_text(encoding="utf-8")
old = """        document.getElementById('cards').innerHTML = cards.map(x =>
            `<div class="col-md-2 col-6"><div class="wg-stat ${x[2]}"><div class="num">${x[1]}</div><div class="label">${x[0]}</div></div></div>`
        ).join('');"""
new = """        document.getElementById('cards').innerHTML = cards.map(function (x) {
            return '<div class="col-md-2 col-6"><div class="wg-stat ' + x[2] + '">'
                + '<div class="num">' + x[1] + '</div><div class="label">' + x[0] + '</div></div></div>';
        }).join('');"""
if old in t:
    t = t.replace(old, new)
    p.write_text(t, encoding="utf-8")
    print("class.jsp cards fixed")
else:
    print("class.jsp PATTERN NOT FOUND")

# ---------- admin/metrics.jsp：三处 map 模板改 + 拼接 ----------
p = views / "admin/metrics.jsp"
t = p.read_text(encoding="utf-8")

old1 = """        document.getElementById('poolCards').innerHTML = [
            ['活跃连接', p.active, 'wg-blue'],
            ['空闲连接', p.idle, 'wg-green'],
            ['等待线程', p.waiting, p.waiting > 0 ? 'wg-red' : 'wg-orange'],
            ['总连接数', p.total, 'wg-purple'],
            ['在线用户(WS)', d.wsOnline, 'wg-blue'],
            ['在线用户(HTTP)', d.httpOnline, 'wg-green']
        ].map(x => `<div class="col-md-2 col-6"><div class="wg-stat ${x[2]}"><div class="num">${x[1]}</div><div class="label">${x[0]}</div></div></div>`).join('');"""
new1 = """        document.getElementById('poolCards').innerHTML = [
            ['活跃连接', p.active, 'wg-blue'],
            ['空闲连接', p.idle, 'wg-green'],
            ['等待线程', p.waiting, p.waiting > 0 ? 'wg-red' : 'wg-orange'],
            ['总连接数', p.total, 'wg-purple'],
            ['在线用户(WS)', d.wsOnline, 'wg-blue'],
            ['在线用户(HTTP)', d.httpOnline, 'wg-green']
        ].map(function (x) {
            return '<div class="col-md-2 col-6"><div class="wg-stat ' + x[2] + '">'
                + '<div class="num">' + x[1] + '</div><div class="label">' + x[0] + '</div></div></div>';
        }).join('');"""

old2 = """            sb.innerHTML = d.slowSql.map(e =>
                `<tr><td class="small">${e.time}</td><td><span class="badge bg-danger">${e.costMs}ms</span></td>
                 <td>${e.paramCount}</td><td class="small font-monospace text-truncate" style="max-width:280px;" title="${e.sql}">${e.sql}</td></tr>`
            ).join('');"""
new2 = """            sb.innerHTML = d.slowSql.map(function (e) {
                return '<tr><td class="small">' + e.time + '</td>'
                    + '<td><span class="badge bg-danger">' + e.costMs + 'ms</span></td>'
                    + '<td>' + e.paramCount + '</td>'
                    + '<td class="small font-monospace text-truncate" style="max-width:280px;" title="' + e.sql + '">' + e.sql + '</td></tr>';
            }).join('');"""

old3 = """        document.getElementById('busList').innerHTML = [
            ['事件总线监听者', d.eventListeners + ' 个（审计/通知/预警/推送）'],
            ['已发布事件总数', d.eventPosted],
            ['异步任务线程池', d.task.running + ' 线程'],
            ['WebSocket 在线', d.wsOnline + ' 人']
        ].map(x => `<li class="list-group-item d-flex justify-content-between"><span>${x[0]}</span><b>${x[1]}</b></li>`).join('');"""
new3 = """        document.getElementById('busList').innerHTML = [
            ['事件总线监听者', d.eventListeners + ' 个（审计/通知/预警/推送）'],
            ['已发布事件总数', d.eventPosted],
            ['异步任务线程池', d.task.running + ' 线程'],
            ['WebSocket 在线', d.wsOnline + ' 人']
        ].map(function (x) {
            return '<li class="list-group-item d-flex justify-content-between"><span>' + x[0]
                + '</span><b>' + x[1] + '</b></li>';
        }).join('');"""

n = 0
for old, new in [(old1, new1), (old2, new2), (old3, new3)]:
    if old in t:
        t = t.replace(old, new)
        n += 1
p.write_text(t, encoding="utf-8")
print(f"metrics.jsp: {n}/3 fixed")
