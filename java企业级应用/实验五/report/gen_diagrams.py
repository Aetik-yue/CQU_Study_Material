# -*- coding: utf-8 -*-
"""生成实验五报告所需的 4 张清晰架构与流程图。"""
import os
import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.patches import FancyBboxPatch

plt.rcParams['font.sans-serif'] = ['Microsoft YaHei', 'SimHei', 'DejaVu Sans']
plt.rcParams['axes.unicode_minus'] = False

OUT_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'figs', 'diagrams')
os.makedirs(OUT_DIR, exist_ok=True)


def box(ax, x, y, w, h, text, fc='#eff6ff', ec='#1d4ed8', tc='#0f172a', fs=10, bold=False, lw=1.5):
    p = FancyBboxPatch((x, y), w, h, boxstyle='round,pad=0.02,rounding_size=0.03',
                       facecolor=fc, edgecolor=ec, linewidth=lw)
    ax.add_patch(p)
    ax.text(x + w / 2, y + h / 2, text, ha='center', va='center',
            fontsize=fs, color=tc, fontweight='bold' if bold else 'normal')


def arrow(ax, x1, y1, x2, y2, color='#475569', label=''):
    ax.annotate('', xy=(x2, y2), xytext=(x1, y1),
                arrowprops=dict(arrowstyle='->', color=color, lw=1.5))
    if label:
        ax.text((x1 + x2) / 2 + 0.01, (y1 + y2) / 2 + 0.01, label, fontsize=8.5, color=color)


def make_func_org():
    fig, ax = plt.subplots(figsize=(10, 5.4), dpi=220)
    ax.set_xlim(0, 1); ax.set_ylim(0, 1); ax.axis('off')
    ax.text(0.5, 0.95, 'CQU NewsPulse 校园新闻网站功能组织图', ha='center', va='center', fontsize=14, fontweight='bold', color='#142b5c')

    box(ax, 0.34, 0.78, 0.32, 0.1, 'CQU NewsPulse\n基于网络爬虫的校园新闻网站', fc='#142b5c', ec='#142b5c', tc='#ffffff', fs=11, bold=True)

    cols = [
        (0.05, '校园资讯门户模块', ['多栏目分类筛选与检索', '日期范围与热榜排序', '沉浸式正文阅读（防XSS）', '点赞、收藏与热词联动', 'CSV 数据一键导出'], '#eff6ff', '#1d4ed8'),
        (0.36, '数据可视化分析模块', ['数据简报与核心指标', '栏目构成环形图', '近14日发文趋势柱状图', '高频关键词 Top15 柱状图', '点击热词跳转检索联动'], '#f0fdf4', '#059669'),
        (0.67, '爬虫调度与安全控制台', ['X-Admin-Token 权限认证', '全量/单源手动触发抓取', '定时增量调度 (@Scheduled)', '数据源启停与策略路由', 'SSRF 校验与执行审计日志'], '#fef2f2', '#b91c1c'),
    ]
    for x, title, items, fc, ec in cols:
        ax.plot([0.5, x + 0.14], [0.78, 0.69], color='#64748b', lw=1.3)
        box(ax, x, 0.59, 0.28, 0.09, title, fc=ec, ec=ec, tc='#ffffff', fs=10.5, bold=True)
        for i, item in enumerate(items):
            iy = 0.47 - i * 0.105
            ax.plot([x + 0.03, x + 0.03], [0.59, iy + 0.04], color=ec, lw=1.0, alpha=0.6)
            ax.plot([x + 0.03, x + 0.05], [iy + 0.04, iy + 0.04], color=ec, lw=1.0, alpha=0.6)
            box(ax, x + 0.05, iy, 0.23, 0.075, item, fc=fc, ec=ec, tc='#1e293b', fs=9.2)

    fig.tight_layout()
    fig.savefig(os.path.join(OUT_DIR, '01-func-org.png'), bbox_inches='tight', facecolor='white')
    plt.close(fig)


def make_architecture():
    fig, ax = plt.subplots(figsize=(10, 5.6), dpi=220)
    ax.set_xlim(0, 1); ax.set_ylim(0, 1); ax.axis('off')
    ax.text(0.5, 0.96, '系统分层架构与设计模式协作图', ha='center', va='center', fontsize=14, fontweight='bold', color='#142b5c')

    layers = [
        (0.77, 0.13, '前端表现层 (Vue 3 + Vite + Element Plus + ECharts)', '#eff6ff', '#1d4ed8',
         ['新闻门户列表/阅读抽屉', 'ECharts 数据看板', '爬虫控制台与Token管理']),
        (0.57, 0.14, '接口与安全网关层 (Spring MVC + Interceptor)', '#fef2f2', '#b91c1c',
         ['NewsController / CrawlerController', 'AdminTokenInterceptor (401鉴权)', 'GlobalExceptionHandler (统一异常)']),
        (0.35, 0.16, '核心业务与爬虫引擎层 (设计模式核心)', '#f0fdf4', '#059669',
         ['模板方法: AbstractNewsCrawlerTemplate', '策略+工厂: NewsParserFactory / Strategy', '观察者: CrawlCompletedEvent + 安全清洗']),
        (0.15, 0.14, '数据持久层与外部数据源 (Spring Data JPA + H2 + Jsoup)', '#f8fafc', '#334155',
         ['H2 嵌入式文件库 (news_article / crawl_source / log)', 'Jsoup 1.18 HTTP 抓取与 Safelist 清洗', '目标站点: news.cqu.edu.cn (SSRF白名单)'])
    ]

    for y, h, title, fc, ec, boxes in layers:
        p = FancyBboxPatch((0.04, y), 0.92, h, boxstyle='round,pad=0.01,rounding_size=0.02',
                           facecolor=fc, edgecolor=ec, linewidth=1.4, linestyle='--')
        ax.add_patch(p)
        ax.text(0.06, y + h - 0.025, title, fontsize=9.8, fontweight='bold', color=ec, va='top')
        bw = 0.27
        for i, btxt in enumerate(boxes):
            bx = 0.065 + i * 0.305
            box(ax, bx, y + 0.015, bw, h - 0.055, btxt, fc='#ffffff', ec=ec, tc='#0f172a', fs=8.8)

    arrow(ax, 0.5, 0.77, 0.5, 0.71, '#1d4ed8', 'Axios REST / JSON')
    arrow(ax, 0.5, 0.57, 0.5, 0.51, '#b91c1c', '策略分发与业务调度')
    arrow(ax, 0.5, 0.35, 0.5, 0.29, '#059669', 'JPA / Jsoup')

    fig.tight_layout()
    fig.savefig(os.path.join(OUT_DIR, '02-architecture.png'), bbox_inches='tight', facecolor='white')
    plt.close(fig)


def make_crawler_flow():
    fig, ax = plt.subplots(figsize=(10, 5.2), dpi=220)
    ax.set_xlim(0, 1); ax.set_ylim(0, 1); ax.axis('off')
    ax.text(0.5, 0.95, '网络爬虫核心执行流程图（模板方法 + 策略路由）', ha='center', va='center', fontsize=14, fontweight='bold', color='#142b5c')

    steps = [
        (0.05, 0.74, 0.19, 0.11, '1. 触发抓取任务\n(手动 / @Scheduled)', '#142b5c', '#ffffff'),
        (0.28, 0.74, 0.20, 0.11, '2. SSRF 白名单校验\nUrlSecurityValidator', '#fef2f2', '#0f172a'),
        (0.52, 0.74, 0.20, 0.11, '3. 策略工厂路由\nNewsParserFactory', '#eff6ff', '#0f172a'),
        (0.76, 0.74, 0.19, 0.11, '4. Jsoup 抓取列表页\n抽取详情 URL 集合', '#eff6ff', '#0f172a'),

        (0.76, 0.44, 0.19, 0.11, '5. 计算 URL SHA-256\n查库判重 (幂等过滤)', '#fffbeb', '#0f172a'),
        (0.52, 0.44, 0.20, 0.11, '6. 礼貌延时 120ms\n抓取详情页 DOM', '#eff6ff', '#0f172a'),
        (0.28, 0.44, 0.20, 0.11, '7. 策略解析字段\n标题/日期/部门/正文', '#eff6ff', '#0f172a'),
        (0.05, 0.44, 0.19, 0.11, '8. XSS Safelist 清洗\n补全图片绝对路径', '#fef2f2', '#0f172a'),

        (0.05, 0.14, 0.25, 0.11, '9. 提取120字摘要与热词\nKeywordExtractor', '#f0fdf4', '#0f172a'),
        (0.37, 0.14, 0.25, 0.11, '10. 持久化写入 H2\nnews_article / source', '#f0fdf4', '#0f172a'),
        (0.69, 0.14, 0.26, 0.11, '11. 记录审计日志并发布\nCrawlCompletedEvent', '#142b5c', '#ffffff'),
    ]

    for x, y, w, h, txt, fc, tc in steps:
        box(ax, x, y, w, h, txt, fc=fc, ec='#1e3a8a', tc=tc, fs=8.8, bold=(tc == '#ffffff'))

    arrow(ax, 0.24, 0.795, 0.28, 0.795)
    arrow(ax, 0.48, 0.795, 0.52, 0.795)
    arrow(ax, 0.72, 0.795, 0.76, 0.795)
    arrow(ax, 0.855, 0.74, 0.855, 0.55)
    arrow(ax, 0.76, 0.495, 0.72, 0.495, label='新URL')
    arrow(ax, 0.52, 0.495, 0.48, 0.495)
    arrow(ax, 0.28, 0.495, 0.24, 0.495)
    arrow(ax, 0.145, 0.44, 0.145, 0.25)
    arrow(ax, 0.30, 0.195, 0.37, 0.195)
    arrow(ax, 0.62, 0.195, 0.69, 0.195)

    fig.tight_layout()
    fig.savefig(os.path.join(OUT_DIR, '03-crawler-flow.png'), bbox_inches='tight', facecolor='white')
    plt.close(fig)


def make_er():
    fig, ax = plt.subplots(figsize=(10, 4.8), dpi=220)
    ax.set_xlim(0, 1); ax.set_ylim(0, 1); ax.axis('off')
    ax.text(0.5, 0.94, '数据库实体关系（E-R）与核心表结构图', ha='center', va='center', fontsize=14, fontweight='bold', color='#142b5c')

    t1 = "crawl_source (数据源配置表)\n" \
         "─────────────────────────\n" \
         "PK  id (BIGINT)\n" \
         "UK  source_code (VARCHAR 32)\n" \
         "    source_name, category_name\n" \
         "    list_url (VARCHAR 512)\n" \
         "    parser_type, enabled\n" \
         "    last_crawl_time, total_crawled"
    t2 = "news_article (新闻文章表)\n" \
         "─────────────────────────\n" \
         "PK  id (BIGINT)\n" \
         "UK  url_hash (CHAR 64, SHA-256)\n" \
         "FK  source_code (VARCHAR 32)\n" \
         "    title, category, source_dept\n" \
         "    author, publish_date, summary\n" \
         "    content_html (CLOB, XSS清洗)\n" \
         "    keywords, cover_image_url\n" \
         "    view_count, liked_count, starred"
    t3 = "crawl_task_log (任务审计日志表)\n" \
         "─────────────────────────\n" \
         "PK  id (BIGINT)\n" \
         "FK  source_code (VARCHAR 32)\n" \
         "    trigger_type, status\n" \
         "    total_found, newly_saved\n" \
         "    skipped_duplicate, failed_count\n" \
         "    duration_ms, started_at"

    box(ax, 0.04, 0.25, 0.27, 0.52, t1, fc='#eff6ff', ec='#1d4ed8', tc='#0f172a', fs=8.8)
    box(ax, 0.365, 0.14, 0.28, 0.68, t2, fc='#f0fdf4', ec='#059669', tc='#0f172a', fs=8.8)
    box(ax, 0.695, 0.25, 0.27, 0.52, t3, fc='#fef2f2', ec='#b91c1c', tc='#0f172a', fs=8.8)

    arrow(ax, 0.31, 0.51, 0.365, 0.51, '#1d4ed8', '1 : N')
    arrow(ax, 0.31, 0.25, 0.695, 0.25, '#b91c1c', '1 : N (source_code)')

    fig.tight_layout()
    fig.savefig(os.path.join(OUT_DIR, '04-er-diagram.png'), bbox_inches='tight', facecolor='white')
    plt.close(fig)


if __name__ == '__main__':
    make_func_org()
    make_architecture()
    make_crawler_flow()
    make_er()
    print('All 4 diagrams generated successfully in', OUT_DIR)

