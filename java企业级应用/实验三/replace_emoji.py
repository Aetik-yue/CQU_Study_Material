# -*- coding: utf-8 -*-
"""批量替换列表工具条与卡头残留 emoji 为 tabler 线性图标（评审：图标体系全站收口）。
   均为逐字面量替换，替换后重扫校验。"""
import pathlib

V = pathlib.Path(r"E:\严浩睿的珍藏学习资料\java企业级应用\实验三\webgrade\src\main\webapp\WEB-INF\views")

REPL = {
    'class/list.jsp': [
        ('<button class="btn btn-sm btn-outline-primary">🔍 搜索</button>',
         '<button class="btn btn-sm btn-outline-primary"><i class="ti ti-search"></i> 搜索</button>'),
        ('onclick="wgEdit(0)">➕ 新增教学班</button>',
         'onclick="wgEdit(0)"><i class="ti ti-plus"></i> 新增教学班</button>'),
    ],
    'course/list.jsp': [
        ('<button class="btn btn-sm btn-outline-primary">🔍 搜索</button>',
         '<button class="btn btn-sm btn-outline-primary"><i class="ti ti-search"></i> 搜索</button>'),
        ('onclick="wgEdit(0)">➕ 新增课程</button>',
         'onclick="wgEdit(0)"><i class="ti ti-plus"></i> 新增课程</button>'),
    ],
    'teacher/list.jsp': [
        ('<button class="btn btn-sm btn-outline-primary">🔍 搜索</button>',
         '<button class="btn btn-sm btn-outline-primary"><i class="ti ti-search"></i> 搜索</button>'),
        ('onclick="wgEdit(0)">➕ 新增教师</button>',
         'onclick="wgEdit(0)"><i class="ti ti-plus"></i> 新增教师</button>'),
    ],
    'rbac/res/list.jsp': [
        ('<button class="btn btn-sm btn-outline-primary">🔍</button>',
         '<button class="btn btn-sm btn-outline-primary"><i class="ti ti-search"></i></button>'),
        ('data-bs-target="#newModal">➕ 新增资源</button>',
         'data-bs-target="#newModal"><i class="ti ti-plus"></i> 新增资源</button>'),
    ],
    'admin/metrics.jsp': [
        ('<h6 class="fw-bold mb-0">📊 运行监控', '<h6 class="fw-bold mb-0"><i class="ti ti-activity"></i> 运行监控'),
        ('<h6 class="fw-bold mb-2">🔌 连接池使用率（HikariCP）</h6>',
         '<h6 class="fw-bold mb-2"><i class="ti ti-database"></i> 连接池使用率（HikariCP）</h6>'),
        ('<h6 class="fw-bold mb-2">🐢 慢 SQL 耗时分布（最近记录，&gt;100ms）</h6>',
         '<h6 class="fw-bold mb-2"><i class="ti ti-clock"></i> 慢 SQL 耗时分布（最近记录，&gt;100ms）</h6>'),
        ('<h6 class="fw-bold mb-3">🐢 慢 SQL（&gt;100ms，环形缓冲最近 100 条）</h6>',
         '<h6 class="fw-bold mb-3"><i class="ti ti-clock"></i> 慢 SQL（&gt;100ms，环形缓冲最近 100 条）</h6>'),
        ('<h6 class="fw-bold mb-3">⚙️ 事件总线 / 任务池 / 在线状态</h6>',
         '<h6 class="fw-bold mb-3"><i class="ti ti-settings"></i> 事件总线 / 任务池 / 在线状态</h6>'),
        ('💡 演示技巧：', '<i class="ti ti-alert-circle"></i> 演示技巧：'),
    ],
    'dashboard/index.jsp': [
        ('<c:when test="${su.teacher}">📈 我的教学班成绩概览（平均分 · 及格率）</c:when>',
         '<c:when test="${su.teacher}"><i class="ti ti-chart-bar"></i> 我的教学班成绩概览（平均分 · 及格率）</c:when>'),
        ('<c:when test="${su.student}">📈 我的已发布成绩一览</c:when>',
         '<c:when test="${su.student}"><i class="ti ti-chart-bar"></i> 我的已发布成绩一览</c:when>'),
        ('<c:otherwise>📈 系统规模概览（在线人数见上方指标卡）</c:otherwise>',
         '<c:otherwise><i class="ti ti-chart-bar"></i> 系统规模概览（在线人数见上方指标卡）</c:otherwise>'),
        ('<h6 class="fw-bold mb-3">⚡ 快捷入口</h6>', '<h6 class="fw-bold mb-3"><i class="ti ti-bolt"></i> 快捷入口</h6>'),
        ('💡 本系统为《Java企业级应用》实验三作品：',
         '<i class="ti ti-info-circle"></i> 本系统为《Java企业级应用》实验三作品：'),
        ('<h6 class="fw-bold mb-3">🕘 最近系统动态</h6>', '<h6 class="fw-bold mb-3"><i class="ti ti-history"></i> 最近系统动态</h6>'),
    ],
}

for rel, pairs in REPL.items():
    p = V / rel
    t = p.read_text(encoding="utf-8")
    for old, new in pairs:
        if old in t:
            t = t.replace(old, new)
            print("OK   ", rel, ":", old[:38].replace("\n", " "))
        else:
            print("MISS ", rel, ":", old[:38].replace("\n", " "))
    p.write_text(t, encoding="utf-8")

print("done")
