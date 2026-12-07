<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 运行监控页（ADMIN）：连接池 / 慢SQL / 事件总线 / 在线状态，15s 自动刷新 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="运行监控"/>
</jsp:include>

<div class="d-flex align-items-center mb-3">
    <h6 class="fw-bold mb-0"><i class="ti ti-activity"></i> 运行监控 <span class="text-secondary small">（15 秒自动刷新）</span></h6>
    <button class="btn btn-sm btn-outline-primary ms-auto" onclick="load()">立即刷新</button>
</div>

<div class="row g-3 mb-4" id="poolCards"></div>

<div class="row g-3 mb-3">
    <div class="col-lg-4">
        <div class="wg-card p-3 h-100">
            <h6 class="fw-bold mb-2"><i class="ti ti-database"></i> 连接池使用率（HikariCP）</h6>
            <div id="poolGauge" style="height: 240px;"></div>
        </div>
    </div>
    <div class="col-lg-8">
        <div class="wg-card p-3 h-100">
            <h6 class="fw-bold mb-2"><i class="ti ti-clock"></i> 慢 SQL 耗时分布（最近记录，&gt;100ms）</h6>
            <div id="slowChart" style="height: 240px;"></div>
        </div>
    </div>
</div>

<div class="row g-3">
    <div class="col-lg-6">
        <div class="wg-card p-3">
            <h6 class="fw-bold mb-3"><i class="ti ti-clock"></i> 慢 SQL（&gt;100ms，环形缓冲最近 100 条）</h6>
            <table class="table wg-table table-sm align-middle">
                <thead><tr><th style="width:150px;">时间</th><th>耗时</th><th>参数数</th><th>SQL</th></tr></thead>
                <tbody id="slowBody">
                <tr><td colspan="4" class="text-center text-secondary py-3">暂无慢 SQL（系统健康）</td></tr>
                </tbody>
            </table>
        </div>
    </div>
    <div class="col-lg-6">
        <div class="wg-card p-3 mb-3">
            <h6 class="fw-bold mb-3"><i class="ti ti-settings"></i> 事件总线 / 任务池 / 在线状态</h6>
            <ul class="list-group list-group-flush small" id="busList"></ul>
        </div>
        <div class="wg-card p-3">
            <div class="small text-secondary">
                <i class="ti ti-alert-circle"></i> 演示技巧：在另一标签页发起一次 CSV 成绩导入，观察本页连接池"活跃连接"与"事件总数"实时变化。
            </div>
        </div>
    </div>
</div>

<script src="${ctx}/static/lib/echarts.min.js"></script>
<script>
    let poolGaugeChart, slowChart;
    const isDarkMx = document.documentElement.getAttribute('data-bs-theme') === 'dark';

    /* '2026-11-09T02:48:47.571872600' → '11-09 02:48:47'（评审：ISO 纳秒时间戳原样渲染拆两行截断） */
    function fmtTime(iso) {
        if (!iso || iso.length < 19) return iso || '';
        return iso.slice(5, 19).replace('T', ' ');
    }

    async function load() {
        const d = await apiGet(ctxPath + '/admin/metrics?act=api');
        // 连接池卡片（语义配色收尾，评审：蓝绿橙紫蓝绿按位轮换、0 等待线程不应配警示橙）
        // 规则：连接类=蓝、空闲/在线=绿、等待>0 才红（0 为健康态）、总连接数=purple 主色计数
        const p = d.pool;
        document.getElementById('poolCards').innerHTML = [
            ['活跃连接', p.active, 'wg-blue'],
            ['空闲连接', p.idle, 'wg-green'],
            ['等待线程', p.waiting, p.waiting > 0 ? 'wg-red' : 'wg-green'],
            ['总连接数', p.total, 'wg-purple'],
            ['在线用户(WS)', d.wsOnline, 'wg-green'],
            ['在线用户(HTTP)', d.httpOnline, 'wg-green']
        ].map(function (x) {
            return '<div class="col-md-2 col-6"><div class="wg-stat ' + x[2] + '">'
                + '<div class="num">' + x[1] + '</div><div class="label">' + x[0] + '</div></div></div>';
        }).join('');
        if (window.wgCountUpAll) window.wgCountUpAll(document.getElementById('poolCards'));

        // 连接池使用率仪表盘（活跃/总连接，真实计算）
        const gEl = document.getElementById('poolGauge');
        poolGaugeChart = wgChart.init(gEl);
        if (p.total > 0) {
            wgChart.clearEmpty(gEl);
            const useRate = Math.round(p.active * 1000 / p.total) / 10;
            poolGaugeChart.setOption(Object.assign({
                series: [{
                    name: '连接池使用率', type: 'gauge', startAngle: 210, endAngle: -30,
                    min: 0, max: 100, splitNumber: 5, radius: '92%', center: ['50%', '58%'],
                    progress: {
                        show: true, width: 14, roundCap: true,
                        itemStyle: { color: wgChart.hGrad('#4dabf7', '#206bc4'),
                                     shadowBlur: 10, shadowColor: 'rgba(32,107,196,.5)' }
                    },
                    axisLine: { lineStyle: { width: 14, color: [[1, 'rgba(134,142,150,.18)']] } },
                    axisTick: { show: false }, splitLine: { show: false },
                    axisLabel: { color: '#94a3b8', fontSize: 10, distance: 14 },
                    pointer: { show: false }, anchor: { show: false },
                    title: { offsetCenter: [0, '42%'], color: '#94a3b8', fontSize: 12 },
                    detail: { valueAnimation: true, offsetCenter: [0, '2%'], fontSize: 22, fontWeight: 700,
                              color: isDarkMx ? '#e2e8f0' : '#1e293b', formatter: '{value}%' },
                    data: [{ value: useRate, name: '活跃 ' + p.active + ' / 总 ' + p.total }]
                }]
            }, wgChart.anim()));
        } else {
            poolGaugeChart.clear();
            wgChart.empty(gEl, '连接池尚未初始化');
        }

        // 慢 SQL 耗时分布（渐变红柱 + 100ms 阈值线 + 条件 dataZoom）
        const sEl = document.getElementById('slowChart');
        slowChart = wgChart.init(sEl);
        if (d.slowSql.length === 0) {
            slowChart.clear();
            wgChart.empty(sEl, '暂无慢 SQL（系统健康）');
        } else {
            wgChart.clearEmpty(sEl);
            const rows = d.slowSql.slice(0, 30);
            // 仅一个/少量数据点时不渲染滑轨 dataZoom（评审：旋转轴文字压在滑轨上）
            const hasSlider = rows.length > 12;
            slowChart.setOption(Object.assign({
                tooltip: {
                    trigger: 'axis', axisPointer: { type: 'shadow' },
                    formatter: function (ps) {
                        const q = ps[0];
                        return q.marker + q.name + '<br/>耗时：<b>' + q.value + 'ms</b>'
                            + '（参数 ' + rows[q.dataIndex].paramCount + ' 个）';
                    }
                },
                grid: { left: 46, right: 20, top: 30, bottom: hasSlider ? 46 : 30 },
                // x 轴用格式化短标签 + 自动稀疏（hideOverlap），不再 24° 斜排溢出
                xAxis: { type: 'category', data: rows.map(function (e) { return fmtTime(e.time); }),
                         axisLabel: { fontSize: 10, hideOverlap: true } },
                yAxis: { type: 'value', name: 'ms', nameTextStyle: { color: '#94a3b8', align: 'right' } },
                dataZoom: hasSlider ? [
                    { type: 'inside', filterMode: 'weakFilter' },
                    { type: 'slider', height: 14, bottom: 8, brushSelect: false,
                      borderColor: 'rgba(134,142,150,.35)', fillerColor: 'rgba(32,107,196,.15)' }
                ] : [{ type: 'inside', filterMode: 'weakFilter' }],
                series: [{
                    name: '耗时', type: 'bar', barWidth: '52%',
                    data: rows.map(function (e) {
                        return { value: e.costMs,
                            itemStyle: { color: wgChart.vGrad('#ff8787', '#e03131'), borderRadius: [5, 5, 0, 0] } };
                    }),
                    emphasis: { itemStyle: { shadowBlur: 12, shadowColor: 'rgba(224,49,49,.45)' } },
                    markLine: {
                        symbol: 'none', silent: true,
                        lineStyle: { color: '#f76707', type: 'dashed' },
                        // insideEndTop：标签画在图内、线顶端上方，不再被卡片右缘截半（评审：「阈」字截半）
                        label: { formatter: '阈值 100ms', color: '#f76707', position: 'insideEndTop' },
                        data: [{ yAxis: 100 }]
                    }
                }]
            }, wgChart.anim()));
        }

        // 慢 SQL
        const sb = document.getElementById('slowBody');
        if (d.slowSql.length === 0) {
            sb.innerHTML = '<tr><td colspan="4" class="text-center text-secondary py-3">暂无慢 SQL（系统健康）</td></tr>';
        } else {
            sb.innerHTML = d.slowSql.map(function (e) {
                return '<tr><td class="small font-monospace text-nowrap" style="width:150px;">' + fmtTime(e.time) + '</td>'
                    + '<td><span class="badge bg-danger">' + e.costMs + 'ms</span></td>'
                    + '<td>' + e.paramCount + '</td>'
                    + '<td class="small font-monospace text-truncate" style="max-width:280px;" title="' + e.sql + '">' + e.sql + '</td></tr>';
            }).join('');
        }

        // 总线状态
        document.getElementById('busList').innerHTML = [
            ['事件总线监听者', d.eventListeners + ' 个（审计/通知/预警/推送）'],
            ['已发布事件总数', d.eventPosted],
            ['异步任务线程池', d.task.running + ' 线程'],
            ['WebSocket 在线', d.wsOnline + ' 人']
        ].map(function (x) {
            return '<li class="list-group-item d-flex justify-content-between"><span>' + x[0]
                + '</span><b>' + x[1] + '</b></li>';
        }).join('');
    }

    document.addEventListener('DOMContentLoaded', () => {
        load();
        setInterval(load, 15000);
    });
    window.addEventListener('resize', () => { poolGaugeChart && poolGaugeChart.resize(); slowChart && slowChart.resize(); });
</script>

<jsp:include page="../common/footer.jsp"/>
