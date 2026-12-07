<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 班级对比大屏（深色全屏，四宫格 ECharts：对比柱线 / Top10 发光条 / 人数环形 / 综合仪表盘） --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="班级对比大屏"/>
</jsp:include>

<script>
    // 大屏模式标记：立即打上类名（body 此刻已由 header.jsp 输出），供下方样式与后续扩展使用
    document.body.classList.add('wg-bigscreen');
</script>
<style>
    /* 大屏模式：隐藏管理端框架（侧栏 + 顶栏），深色大屏占满全宽；
       返回统计 / 全屏 / 计时器由页内工具条提供（评审：大屏被 244px 侧栏+顶栏挤压） */
    body.wg-bigscreen .wg-sidebar,
    body.wg-bigscreen .wg-topbar { display: none !important; }
    /* 一屏适配（评审：全宽化后 711px 视口出现滚动条、底部两卡被裁半）：
       .wg-main 锁 100vh（footer 是 .wg-main 的直接子元素），.wg-content 弹性填充，
       四宫格 grid 占满剩余高度 */
    body.wg-bigscreen .wg-main { height: 100vh; overflow: hidden; }
    body.wg-bigscreen .wg-content {
        flex: 1;
        min-height: 0;
        max-width: none;
        padding: 14px 20px 6px;
        display: flex;
        flex-direction: column;
        gap: 10px;
    }
    body.wg-bigscreen .bs-grid {
        flex: 1;
        min-height: 0;
        display: grid;
        grid-template-columns: 1fr 1fr;
        grid-template-rows: 1fr 1fr;
        gap: 10px;
    }
    body.wg-bigscreen .bs-card {
        display: flex;
        flex-direction: column;
        min-height: 0;
        overflow: hidden;
    }
    body.wg-bigscreen .bs-card h6 { flex-shrink: 0; }
    body.wg-bigscreen .bs-card .bs-chart { flex: 1; min-height: 0; }
    body.wg-bigscreen footer { flex-shrink: 0; padding-bottom: 2px !important; }
    /* 控件暗色化（评审：白色下拉是深色大屏上最亮的浅色块）：深底浅字描边，与工具条按钮统一 */
    body.wg-bigscreen .form-select {
        background-color: #16203a !important;
        color: #e2e8f0 !important;
        border-color: #2b3a55 !important;
        background-image: url("data:image/svg+xml,%3csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 16 16'%3e%3cpath fill='none' stroke='%2394a3b8' stroke-linecap='round' stroke-linejoin='round' stroke-width='2' d='m2 5 6 6 6-6'/%3e%3c/svg%3e") !important;
    }
    body.wg-bigscreen .form-select:focus {
        border-color: #4dabf7 !important;
        box-shadow: 0 0 0 .2rem rgba(77, 171, 247, .25) !important;
    }
    body.wg-bigscreen .form-select option { background-color: #16203a; color: #e2e8f0; }
    /* 大屏专属：整页深空背景（覆盖浅色主题） */
    body.wg-layout, .wg-main { background: #0b1220 !important; }
    .wg-topbar {
        background: rgba(13, 20, 34, .92) !important;
        border-color: #1e293b !important;
        color: #e2e8f0;
    }
    .wg-topbar .fw-semibold { color: #e2e8f0 !important; }
    .wg-topbar .small { color: #94a3b8 !important; }
    .wg-topbar .wg-avatar { box-shadow: 0 0 0 2px #1e293b; }
    .wg-topbar .wg-icon-btn { background: #1b2537; border-color: #2b3a55; color: #94a3b8; }
    footer { color: #475569 !important; }
    /* 大屏卡片：深色玻璃 + 霓虹描边 */
    .bs-card {
        background: linear-gradient(160deg, #101b30 0%, #0f172a 58%, #0d1426 100%);
        border: 1px solid #1e293b;
        border-radius: 10px;
        box-shadow: 0 6px 24px rgba(2, 6, 23, .55), inset 0 1px 0 rgba(148, 163, 184, .07);
    }
    .bs-card h6 { color: #e2e8f0; letter-spacing: .04em; }
    .bs-card h6::before {
        content: ''; display: inline-block; width: 3px; height: 13px; margin-right: 8px;
        border-radius: 2px; background: linear-gradient(180deg, #4dabf7, #206bc4);
        box-shadow: 0 0 8px rgba(77, 171, 247, .8); transform: translateY(1px);
    }
    #bsClock { font-variant-numeric: tabular-nums; letter-spacing: .08em; }
    /* 窄屏回退：grid 单列，恢复纵向滚动 */
    @media (max-width: 768px) {
        body.wg-bigscreen .wg-main { height: auto; overflow: visible; }
        body.wg-bigscreen .wg-content { flex: none; }
        body.wg-bigscreen .bs-grid { grid-template-columns: 1fr; grid-template-rows: none; }
        body.wg-bigscreen .bs-card .bs-chart { height: 300px; flex: none; }
    }
</style>

<div class="d-flex gap-2 align-items-center mb-0">
    <select class="form-select form-select-sm" id="courseSel" style="width: 300px;">
        <c:forEach var="c" items="${classes}">
            <option value="${c.courseId}" ${c.courseId == classes[0].courseId ? 'selected' : ''}>${c.courseName}</option>
        </c:forEach>
    </select>
    <button class="btn btn-sm btn-outline-light" onclick="goFull()">⛶ 全屏</button>
    <a class="btn btn-sm btn-outline-light ms-auto" href="${ctx}/stats">← 返回统计</a>
    <span id="bsClock" class="small text-secondary font-monospace" title="实时时钟">--:--:--</span>
</div>

<%-- 四宫格 100vh grid 布局（chart 容器由 .bs-chart 弹性填充） --%>
<div class="bs-grid">
    <div class="bs-card p-3">
        <h6 class="fw-bold mb-2">各班平均分与及格率</h6>
        <div id="c1" class="bs-chart"></div></div>
    <div class="bs-card p-3">
        <h6 class="fw-bold mb-2">Top10 学生总分</h6>
        <div id="c2" class="bs-chart"></div></div>
    <div class="bs-card p-3">
        <h6 class="fw-bold mb-2">各班参考人数</h6>
        <div id="c3" class="bs-chart"></div></div>
    <div class="bs-card p-3">
        <h6 class="fw-bold mb-2">课程综合指标（按人数加权）</h6>
        <div id="c4" class="bs-chart"></div></div>
</div>

<script src="${ctx}/static/lib/echarts.min.js"></script>
<script>
    const charts = { c1: null, c2: null, c3: null, c4: null };

    /* 大屏深色 tooltip（覆盖 wg 主题默认浅色，保证高对比可读） */
    function darkTip(extra) {
        return Object.assign({
            backgroundColor: 'rgba(13, 20, 34, .95)', borderColor: '#334155', borderWidth: 1,
            padding: [8, 12], textStyle: { color: '#e2e8f0', fontSize: 12 },
            extraCssText: 'border-radius:8px;box-shadow:0 8px 24px rgba(2,6,23,.5);'
        }, extra || {});
    }

    /* 各班平均分（渐变圆角柱）+ 及格率（平滑发光折线 + 渐隐面积） */
    function renderC1(classes) {
        const el = document.getElementById('c1');
        const ch = charts.c1 = wgChart.init(el);
        if (!classes.length) { ch.clear(); wgChart.empty(el, '该课程暂无教学班数据'); return; }
        wgChart.clearEmpty(el);
        ch.setOption(Object.assign({
            tooltip: darkTip({ trigger: 'axis', axisPointer: { type: 'shadow' } }),
            legend: { top: 0, textStyle: { color: '#94a3b8' } },
            grid: { left: 40, right: 46, top: 44, bottom: 28 },
            xAxis: { type: 'category', data: classes.map(function (x) { return x.name; }),
                     axisLabel: { color: '#94a3b8', fontSize: 11, interval: 0 } },
            yAxis: [
                { type: 'value', max: 100, axisLabel: { color: '#94a3b8' },
                  splitLine: { lineStyle: { color: 'rgba(148,163,184,.15)' } } },
                { type: 'value', max: 100, axisLabel: { color: '#94a3b8', formatter: '{value}%' },
                  splitLine: { show: false } }
            ],
            series: [
                { name: '平均分', type: 'bar', barWidth: '42%',
                  data: classes.map(function (x) {
                      // 无已发布成绩（cnt=0）传 null：不画 0 柱
                      return { value: x.cnt > 0 ? x.avg : null,
                          itemStyle: { color: wgChart.vGrad('rgba(77,171,247,.98)', 'rgba(32,107,196,.5)'), borderRadius: [6, 6, 0, 0] } };
                  }),
                  emphasis: { itemStyle: { shadowBlur: 16, shadowColor: 'rgba(77,171,247,.55)' } } },
                { name: '及格率', type: 'line', yAxisIndex: 1, smooth: .4,
                  symbol: 'circle', symbolSize: 7,
                  // cnt=0 → null：ECharts 默认断线（未开 connectNulls），消除 95.7%→0 的 V 形误导陡崖
                  data: classes.map(function (x) { return x.cnt > 0 ? x.passRate : null; }),
                  // 单点也能读数（评审：只剩 3px 孤立绿点且无数值标签）
                  label: { show: true, position: 'top', fontSize: 12, fontWeight: 600, color: '#51cf66',
                           formatter: function (p) { return p.value == null ? '' : p.value + '%'; } },
                  lineStyle: wgChart.glow('#2fb344', 3, 14),
                  itemStyle: { color: '#2fb344', borderColor: '#0b1220', borderWidth: 2 },
                  areaStyle: wgChart.areaGrad('#2fb344', .18) }
            ]
        }, wgChart.anim()));
    }

    /* Top10 学生：横向渐变条，前三名金银铜 rich 排名标签 */
    function renderC2(tops) {
        const el = document.getElementById('c2');
        const ch = charts.c2 = wgChart.init(el);
        if (!tops.length) { ch.clear(); wgChart.empty(el, '该课程暂无已发布成绩'); return; }
        wgChart.clearEmpty(el);
        const rev = tops.slice(0, 10).reverse();   // 类目轴自下而上，反转后第一名显示在最上方
        const tone = function (rank) {
            if (rank === 1) return ['#ffe066', '#f59f00'];
            if (rank === 2) return ['#e9ecef', '#adb5bd'];
            if (rank === 3) return ['#ffd8a8', '#f76707'];
            return ['#ff922b', '#e8590c'];
        };
        ch.setOption(Object.assign({
            tooltip: darkTip({
                trigger: 'axis', axisPointer: { type: 'shadow' },
                formatter: function (ps) {
                    const q = ps[0];
                    return q.marker + q.name + '　总分：<b>' + q.value + '</b>';
                }
            }),
            grid: { left: 108, right: 54, top: 14, bottom: 26 },
            xAxis: { type: 'value', max: 100, axisLabel: { color: '#94a3b8' },
                     splitLine: { lineStyle: { color: 'rgba(148,163,184,.15)' } } },
            yAxis: {
                type: 'category', data: rev.map(function (x) { return x.name; }),
                axisLabel: {
                    color: '#e2e8f0', fontSize: 12,
                    formatter: function (name, idx) {
                        const rank = rev.length - idx;
                        return '{r' + Math.min(rank, 4) + '|' + rank + '} ' + name;
                    },
                    rich: {
                        r1: { color: '#ffd43b', fontWeight: 700, fontSize: 12 },
                        r2: { color: '#dee2e6', fontWeight: 700, fontSize: 12 },
                        r3: { color: '#ffd8a8', fontWeight: 700, fontSize: 12 },
                        r4: { color: '#94a3b8', fontSize: 11 }
                    }
                }
            },
            series: [{
                name: '总分', type: 'bar', barWidth: 14,
                data: rev.map(function (x, i) {
                    const rank = rev.length - i;
                    return {
                        value: x.total,
                        itemStyle: { color: wgChart.hGrad(tone(rank)[0], tone(rank)[1]), borderRadius: [0, 7, 7, 0] },
                        label: {
                            show: true, position: 'right', fontSize: 11,
                            color: rank <= 3 ? '#ffd43b' : '#e2e8f0',
                            fontWeight: rank <= 3 ? 700 : 400, formatter: '{c} 分'
                        }
                    };
                }),
                showBackground: true,
                backgroundStyle: { color: 'rgba(148,163,184,.10)', borderRadius: [0, 7, 7, 0] },
                emphasis: { itemStyle: { shadowBlur: 14, shadowColor: 'rgba(255,224,102,.4)' } }
            }]
        }, wgChart.anim()));
    }

    /* 各班参考人数：圆角扇区深色环形图 */
    function renderC3(classes) {
        const el = document.getElementById('c3');
        const ch = charts.c3 = wgChart.init(el);
        // 0 人班级不进 data（评审：两个悬空“0 人”标注相互重叠、引导线交叉）
        const valid = classes.filter(function (x) { return (x.cnt || 0) > 0; });
        const sum = valid.reduce(function (a, x) { return a + (x.cnt || 0); }, 0);
        if (!valid.length || sum === 0) { ch.clear(); wgChart.empty(el, '暂无参考人数数据'); return; }
        wgChart.clearEmpty(el);
        ch.setOption(Object.assign({
            color: ['#4dabf7', '#2fb344', '#f76707', '#6741d9', '#22b8cf', '#fab005', '#e64980', '#94a3b8'],
            tooltip: darkTip({
                trigger: 'item',
                formatter: function (it) { return it.marker + it.name + '<br/>参考人数：<b>' + it.value + '</b> 人（' + it.percent + '%）'; }
            }),
            // 环心总数标注（评审：过滤零值后环图无任何数值读数，成了纯装饰）
            title: {
                text: String(sum), subtext: '总参考人数', left: 'center', top: '38%',
                textStyle: { fontSize: 24, fontWeight: 700, color: '#e2e8f0' },
                subtextStyle: { fontSize: 11, color: '#94a3b8' }
            },
            legend: { bottom: 0, textStyle: { color: '#94a3b8' }, itemWidth: 12, itemHeight: 12 },
            series: [{
                name: '参考人数', type: 'pie', radius: ['42%', '64%'], center: ['50%', '44%'],
                itemStyle: { borderRadius: 7, borderColor: '#0f172a', borderWidth: 2 },
                label: { color: '#cbd5e1', fontSize: 11, formatter: '{b}\n{c} 人' },
                labelLine: { length: 10, length2: 12, lineStyle: { color: '#64748b' } },
                emphasis: { scale: true, scaleSize: 5, itemStyle: { shadowBlur: 18, shadowColor: 'rgba(2,6,23,.7)' } },
                data: valid.map(function (x) { return { name: x.name, value: x.cnt || 0 }; })
            }]
        }, wgChart.anim()));
    }

    /* 课程综合指标：加权平均分 / 加权及格率 双仪表盘（进度环 + 数值动画） */
    function renderC4(wAvg, wPassRate, hasData) {
        const el = document.getElementById('c4');
        const ch = charts.c4 = wgChart.init(el);
        if (!hasData) { ch.clear(); wgChart.empty(el, '该课程暂无已发布成绩'); return; }
        wgChart.clearEmpty(el);
        const gauge = function (cx, colorL, colorR, unit) {
            return {
                type: 'gauge', center: [cx, '56%'], radius: '86%',
                startAngle: 210, endAngle: -30, min: 0, max: 100, splitNumber: 5,
                progress: {
                    show: true, width: 13, roundCap: true,
                    itemStyle: {
                        color: wgChart.hGrad(colorL, colorR),
                        shadowBlur: 12, shadowColor: colorR
                    }
                },
                axisLine: { lineStyle: { width: 13, color: [[1, 'rgba(148,163,184,.16)']] } },
                axisTick: { show: false }, splitLine: { show: false }, axisLabel: { show: false },
                pointer: { show: false }, anchor: { show: false },
                title: { offsetCenter: [0, '42%'], color: '#94a3b8', fontSize: 12 },
                detail: {
                    valueAnimation: true, offsetCenter: [0, '4%'],
                    color: '#e2e8f0', fontSize: 24, fontWeight: 700, formatter: unit
                }
            };
        };
        ch.setOption(Object.assign({
            series: [
                Object.assign(gauge('27%', '#4dabf7', '#206bc4', '{value}'), {
                    name: '加权平均分', data: [{ value: wAvg, name: '加权平均分' }]
                }),
                Object.assign(gauge('73%', '#51cf66', '#2fb344', '{value}%'), {
                    name: '加权及格率', data: [{ value: wPassRate, name: '加权及格率' }]
                })
            ]
        }, wgChart.anim()));
    }

    async function load() {
        const courseId = document.getElementById('courseSel').value;
        const d = await apiGet(ctxPath + '/stats?act=apiBigscreen&courseId=' + courseId);
        const classes = d.classes || [];
        const tops = d.top || [];
        // 按参考人数加权的综合平均分 / 及格率（真实聚合，不虚构）
        let wSum = 0, wPass = 0, wCnt = 0;
        classes.forEach(function (x) {
            const n = x.cnt || 0;
            wSum += (x.avg || 0) * n;
            wPass += (x.passRate || 0) * n;
            wCnt += n;
        });
        const wAvg = wCnt ? Math.round(wSum / wCnt * 10) / 10 : 0;
        const wPassRate = wCnt ? Math.round(wPass / wCnt * 10) / 10 : 0;
        renderC1(classes);
        renderC2(tops);
        renderC3(classes);
        renderC4(wAvg, wPassRate, wCnt > 0);
    }

    function goFull() { document.documentElement.requestFullscreen && document.documentElement.requestFullscreen(); }

    /* 顶部实时时钟（等宽数字跳动） */
    function tickClock() {
        const t = new Date();
        const p2 = function (n) { return (n < 10 ? '0' : '') + n; };
        const el = document.getElementById('bsClock');
        if (el) el.textContent = p2(t.getHours()) + ':' + p2(t.getMinutes()) + ':' + p2(t.getSeconds());
    }
    setInterval(tickClock, 1000);

    document.getElementById('courseSel').addEventListener('change', load);
    window.addEventListener('resize', function () {
        [charts.c1, charts.c2, charts.c3, charts.c4].forEach(function (ch) { ch && ch.resize(); });
    });
    tickClock();
    document.addEventListener('DOMContentLoaded', load);
</script>

<jsp:include page="../common/footer.jsp"/>
