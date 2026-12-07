<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 工作台仪表盘：按角色渲染指标卡 + 最近审计 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="工作台"/>
</jsp:include>

<style>
    /* 中性黑卡（wg-dark）的装饰圆/图标提亮（评审：深灰 on 近黑几乎不可见，语义化换色的副作用） */
    .wg-stat.wg-dark::after { background: rgba(255, 255, 255, .22); }
    .wg-stat.wg-dark .ico { opacity: .5; color: #cbd5e1; }
</style>

<%-- KPI 语义配色（评审）：预警/异常=red、待发布=orange、在线=green、用户类=blue、无语义计数=purple/dark 中性 --%>
<div class="row g-3 mb-4">
    <c:if test="${su.admin}">
        <div class="col-md-3 col-6"><div class="wg-stat wg-blue"><i class="ti ti-users ico"></i><div class="num">${cards.users}</div><div class="label">系统用户</div></div></div>
        <div class="col-md-3 col-6"><div class="wg-stat wg-dark"><i class="ti ti-users-group ico"></i><div class="num">${cards.students}</div><div class="label">在册学生</div></div></div>
        <div class="col-md-3 col-6"><div class="wg-stat wg-purple"><i class="ti ti-school ico"></i><div class="num">${cards.classes}</div><div class="label">教学班</div></div></div>
        <div class="col-md-3 col-6"><div class="wg-stat wg-green"><i class="ti ti-wifi ico"></i><div class="num">${cards.online}</div><div class="label">在线人数</div></div></div>
    </c:if>
    <c:if test="${su.teacher}">
        <div class="col-md-3 col-6"><div class="wg-stat wg-blue"><i class="ti ti-school ico"></i><div class="num">${cards.classes}</div><div class="label">我的教学班</div></div></div>
        <div class="col-md-3 col-6"><div class="wg-stat wg-orange"><i class="ti ti-pencil ico"></i><div class="num">${cards.draftClasses}</div><div class="label">待发布成绩班级</div></div></div>
        <div class="col-md-3 col-6"><div class="wg-stat ${cards.warnings > 0 ? 'wg-red' : 'wg-green'}"><i class="ti ti-alert-triangle ico"></i><div class="num">${cards.warnings}</div><div class="label">预警学生</div></div></div>
        <div class="col-md-3 col-6"><div class="wg-stat wg-dark"><i class="ti ti-bell ico"></i><div class="num">${cards.unread}</div><div class="label">未读通知</div></div></div>
    </c:if>
    <c:if test="${su.student}">
        <div class="col-md-4 col-6"><div class="wg-stat wg-blue"><i class="ti ti-book ico"></i><div class="num">${cards.courses}</div><div class="label">已修课程</div></div></div>
        <div class="col-md-4 col-6"><div class="wg-stat wg-purple"><i class="ti ti-chart-line ico"></i><div class="num">${cards.avg}</div><div class="label">平均总分</div></div></div>
        <div class="col-md-4 col-6"><div class="wg-stat wg-dark"><i class="ti ti-bell ico"></i><div class="num">${cards.unread}</div><div class="label">未读通知</div></div></div>
    </c:if>
</div>

<div class="row g-3 mb-3">
    <div class="col-12">
        <div class="wg-card p-3">
            <h6 class="fw-bold mb-2">
                <c:choose>
                    <c:when test="${su.teacher}"><i class="ti ti-chart-bar"></i> 我的教学班成绩概览（平均分 · 及格率）</c:when>
                    <c:when test="${su.student}"><i class="ti ti-chart-bar"></i> 我的已发布成绩一览</c:when>
                    <c:otherwise><i class="ti ti-chart-bar"></i> 系统规模概览（在线人数见上方指标卡）</c:otherwise>
                </c:choose>
            </h6>
            <div id="dashChart" style="height: 300px;"></div>
        </div>
    </div>
</div>

<div class="row g-3">
    <div class="col-lg-7">
        <div class="wg-card p-3 h-100">
            <h6 class="fw-bold mb-3"><i class="ti ti-bolt"></i> 快捷入口</h6>
            <div class="d-flex flex-wrap gap-2">
                <c:if test="${su.admin}">
                    <a class="btn btn-outline-primary btn-sm" href="${ctx}/students">学生管理</a>
                    <a class="btn btn-outline-primary btn-sm" href="${ctx}/classes">教学班管理</a>
                    <a class="btn btn-outline-primary btn-sm" href="${ctx}/admin/users">用户管理</a>
                    <a class="btn btn-outline-primary btn-sm" href="${ctx}/admin/audit">审计日志</a>
                    <a class="btn btn-outline-primary btn-sm" href="${ctx}/admin/metrics">运行监控</a>
                </c:if>
                <c:if test="${su.teacher}">
                    <a class="btn btn-outline-primary btn-sm" href="${ctx}/scores">成绩录入</a>
                    <a class="btn btn-outline-primary btn-sm" href="${ctx}/stats">统计分析</a>
                    <a class="btn btn-outline-primary btn-sm" href="${ctx}/warnings">成绩预警</a>
                </c:if>
                <c:if test="${su.student}">
                    <a class="btn btn-outline-primary btn-sm" href="${ctx}/selects">我的选课</a>
                    <a class="btn btn-outline-primary btn-sm" href="${ctx}/my/scores">我的成绩</a>
                </c:if>
            </div>
            <hr>
            <div class="small text-secondary">
                <i class="ti ti-info-circle"></i> 本系统为《Java企业级应用》实验三作品：单体 Java Web 应用，
                服务端基于 Servlet / Filter / Listener 原生技术 + 自研 JdbcTemplate，
                权限模型综合实验二 RBAC，业务模型综合实验一成绩管理。
            </div>
        </div>
    </div>
    <div class="col-lg-5">
        <div class="wg-card p-3 h-100">
            <h6 class="fw-bold mb-3"><i class="ti ti-history"></i> 最近系统动态</h6>
            <c:forEach var="a" items="${recentAudit}">
                <div class="d-flex justify-content-between border-bottom py-2 small">
                    <span>
                        <span class="badge ${a.result == 'SUCCESS' ? 'bg-success-subtle text-success-emphasis' : 'bg-danger-subtle text-danger-emphasis'}">${a.module}</span>
                        ${a.username} · ${a.operation}
                    </span>
                    <span class="text-secondary">${a.durationMs}ms</span>
                </div>
            </c:forEach>
            <c:if test="${empty recentAudit}"><div class="text-secondary small py-3">暂无记录</div></c:if>
        </div>
    </div>
</div>

<script src="${ctx}/static/lib/echarts.min.js"></script>
<script>
    let dashChart;
    const isDarkDash = document.documentElement.getAttribute('data-bs-theme') === 'dark';
    const dashLabel = isDarkDash ? '#e2e8f0' : '#495057';

    /* 工作台角色图表：教师=各班均分柱+及格率发光线；学生=课程总分横条+及格线；管理员=规模横条 */
    async function loadDashChart() {
        const el = document.getElementById('dashChart');
        if (!el || typeof echarts === 'undefined') return;
        try {
            const d = await apiGet(ctxPath + '/stats?act=apiDashboard');
            dashChart = wgChart.init(el);
            if (!d.items || d.items.length === 0) {
                dashChart.clear();
                wgChart.empty(el, '暂无图表数据');
                return;
            }
            wgChart.clearEmpty(el);
            if (d.role === 'teacher') {
                dashChart.setOption(Object.assign({
                    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
                    legend: { top: 0 },
                    grid: { left: 40, right: 44, top: 34, bottom: 26 },
                    xAxis: { type: 'category', data: d.items.map(function (x) { return x.name; }),
                             axisLabel: { interval: 0, fontSize: 11 } },
                    yAxis: [
                        { type: 'value', max: 100, name: '平均分',
                          nameTextStyle: { color: '#94a3b8', align: 'right' } },
                        { type: 'value', max: 100, axisLabel: { formatter: '{value}%' }, splitLine: { show: false } }
                    ],
                    series: [
                        { name: '平均分', type: 'bar', barWidth: '40%',
                          data: d.items.map(function (x) {
                              // 无已发布成绩的班级传 null（不画 0 柱），避免误导
                              return { value: x.cnt > 0 ? x.avg : null,
                                  itemStyle: { color: wgChart.vGrad('#4dabf7', '#206bc4'), borderRadius: [6, 6, 0, 0] } };
                          }),
                          emphasis: { itemStyle: { shadowBlur: 12, shadowColor: 'rgba(32,107,196,.4)' } } },
                        { name: '及格率', type: 'line', yAxisIndex: 1, smooth: .4,
                          symbol: 'circle', symbolSize: 7,
                          // cnt=0 → null：ECharts 默认断线（未开 connectNulls），消除 95%→0 的误导陡崖
                          data: d.items.map(function (x) { return x.cnt > 0 ? x.passRate : null; }),
                          // 单点也能读数（评审：只剩 3px 孤立绿点且无数值标签）
                          label: { show: true, position: 'top', fontSize: 12, fontWeight: 600, color: '#2fb344',
                                   formatter: function (p) { return p.value == null ? '' : p.value + '%'; } },
                          lineStyle: wgChart.glow('#2fb344', 3, 10),
                          itemStyle: { color: '#2fb344', borderColor: '#fff', borderWidth: 1.5 },
                          areaStyle: wgChart.areaGrad('#2fb344', .16) }
                    ]
                }, wgChart.anim()));
            } else if (d.role === 'student') {
                const rev = d.items.slice(0, 12).reverse();
                const tone = function (t) {
                    return t >= 90 ? ['#63e6be', '#2fb344'] : t >= 80 ? ['#74c0fc', '#206bc4']
                         : t >= 60 ? ['#ffc078', '#f76707'] : ['#ff8787', '#e03131'];
                };
                dashChart.setOption(Object.assign({
                    tooltip: {
                        trigger: 'axis', axisPointer: { type: 'shadow' },
                        formatter: function (ps) {
                            const q = ps[0];
                            return q.marker + q.name + '　总分：<b>' + q.value + '</b>';
                        }
                    },
                    grid: { left: 20, right: 54, top: 34, bottom: 26, containLabel: true },
                    xAxis: { type: 'value', max: 100, axisLabel: { formatter: '{value} 分' } },
                    yAxis: {
                        type: 'category', data: rev.map(function (x) { return x.name; }),
                        axisLabel: { fontSize: 12, width: 118, overflow: 'truncate' }
                    },
                    series: [{
                        name: '总分', type: 'bar', barWidth: 14,
                        data: rev.map(function (x) {
                            return { value: x.total,
                                itemStyle: { color: wgChart.hGrad(tone(x.total)[0], tone(x.total)[1]), borderRadius: [0, 7, 7, 0] } };
                        }),
                        showBackground: true,
                        backgroundStyle: { color: 'rgba(32,107,196,.07)', borderRadius: [0, 7, 7, 0] },
                        label: { show: true, position: 'right', fontWeight: 600, color: dashLabel },
                        markLine: {
                            symbol: 'none', silent: true,
                            lineStyle: { color: '#e03131', type: 'dashed' },
                            label: { formatter: '及格线 60', color: '#e03131', position: 'end' },
                            data: [{ xAxis: 60 }]
                        }
                    }]
                }, wgChart.anim()));
            } else {
                // 管理员：仅“规模”三项（用户/学生/班级）入图，在线数由上方 KPI 卡表达——
                // 消除 0~1 与 0~30 两种量纲混入同一坐标轴（评审：在线(WS) 0 行整行空白）
                const scaleItems = d.items.filter(function (x) { return x.name.indexOf('在线') !== 0; });
                dashChart.setOption(Object.assign({
                    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
                    grid: { left: 20, right: 56, top: 14, bottom: 26, containLabel: true },
                    xAxis: { type: 'value', minInterval: 1 },
                    yAxis: { type: 'category', data: scaleItems.map(function (x) { return x.name; }),
                             axisLabel: { fontSize: 12 } },
                    series: [{
                        name: '数量', type: 'bar', barWidth: 16,
                        data: scaleItems.map(function (x) {
                            return { value: x.value,
                                itemStyle: { color: wgChart.hGrad('#b197fc', '#6741d9'), borderRadius: [0, 7, 7, 0] } };
                        }),
                        showBackground: true,
                        backgroundStyle: { color: 'rgba(103,65,217,.07)', borderRadius: [0, 7, 7, 0] },
                        label: { show: true, position: 'right', fontWeight: 700, color: dashLabel }
                    }]
                }, wgChart.anim()));
            }
        } catch (e) { /* 工作台图表静默降级，不影响原有卡片 */ }
    }

    window.addEventListener('resize', function () { dashChart && dashChart.resize(); });
    document.addEventListener('DOMContentLoaded', loadDashChart);
</script>

<jsp:include page="../common/footer.jsp"/>
