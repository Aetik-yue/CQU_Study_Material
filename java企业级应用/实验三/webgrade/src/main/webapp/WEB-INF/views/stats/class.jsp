<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 班级统计分析：指标卡片 + 分数段渐变直方图 + 四分项均值条形图 + 等级构成环形图 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="统计分析"/>
</jsp:include>

<div class="d-flex gap-2 align-items-center mb-3">
    <select class="form-select form-select-sm" id="classSel" style="width: 320px;"
            onchange="location.href=ctxPath+'/stats?act=class&classId='+this.value">
        <c:forEach var="c" items="${classes}">
            <option value="${c.id}" ${c.id == classId ? 'selected' : ''}>${c.className} · ${c.courseName}</option>
        </c:forEach>
    </select>
    <a class="btn btn-sm btn-outline-primary ms-auto" href="${ctx}/stats?act=bigscreen"><i class="ti ti-device-desktop"></i> 班级对比大屏</a>
</div>

<div id="cards" class="row g-3 mb-4"></div>

<div class="wg-card p-3 mb-3">
    <%-- 分段配色语义图例（评审：橙黄蓝绿分段色无任何图例说明，读者只能猜） --%>
    <div class="d-flex align-items-center justify-content-between flex-wrap gap-2 mb-2">
        <h6 class="fw-bold mb-0">总分分布直方图（10 分一段）</h6>
        <span class="d-inline-flex align-items-center flex-wrap gap-3 small text-secondary">
            <span class="d-inline-flex align-items-center gap-1">
                <i style="display:inline-block;width:10px;height:10px;border-radius:3px;background:#e8590c;"></i>不及格 &lt;60
            </span>
            <span class="d-inline-flex align-items-center gap-1">
                <i style="display:inline-block;width:10px;height:10px;border-radius:3px;background:#f59f00;"></i>临界 60-70
            </span>
            <span class="d-inline-flex align-items-center gap-1">
                <i style="display:inline-block;width:10px;height:10px;border-radius:3px;background:#1c7ed6;"></i>中段 70-90
            </span>
            <span class="d-inline-flex align-items-center gap-1">
                <i style="display:inline-block;width:10px;height:10px;border-radius:3px;background:#2fb344;"></i>优秀 ≥90
            </span>
        </span>
    </div>
    <div id="distChart" style="height: 380px;"></div>
</div>

<div class="row g-3">
    <div class="col-lg-6">
        <div class="wg-card p-3 h-100">
            <h6 class="fw-bold mb-2">四分项班级均值（已发布成绩）</h6>
            <div id="stageChart" style="height: 280px;"></div>
        </div>
    </div>
    <div class="col-lg-6">
        <div class="wg-card p-3 h-100">
            <h6 class="fw-bold mb-2">成绩等级构成</h6>
            <div id="gradeChart" style="height: 280px;"></div>
        </div>
    </div>
</div>

<script src="${ctx}/static/lib/echarts.min.js"></script>
<script>
    const classId = ${empty classId ? 0 : classId};
    let distChart, stageChart, gradeChart;
    const isDark = document.documentElement.getAttribute('data-bs-theme') === 'dark';
    const ringBorder = isDark ? '#1a1d2b' : '#ffffff';

    function statColor(rate) { return rate >= 90 ? 'wg-green' : rate >= 75 ? 'wg-blue' : 'wg-orange'; }

    /* 分数段语义配色（与卡片上方图例一致）：橙（不及格 <60）→ 黄（临界 60-70）→ 蓝（中段 70-90）→ 绿（优秀 ≥90） */
    const BAR_TONES = [
        ['#f76707', '#e8590c'], ['#f76707', '#e8590c'], ['#f76707', '#e8590c'],
        ['#f76707', '#e8590c'], ['#f76707', '#e8590c'], ['#f76707', '#e8590c'],
        ['#ffd43b', '#f59f00'], ['#4dabf7', '#1c7ed6'], ['#339af0', '#1c7ed6'], ['#51cf66', '#2fb344']
    ];
    const GRADE_COLORS = { A: '#2fb344', B: '#206bc4', C: '#f59f00', D: '#f76707', F: '#e03131' };
    const RANGES = ['0-10', '10-20', '20-30', '30-40', '40-50', '50-60', '60-70', '70-80', '80-90', '90-100'];

    async function load() {
        try {
            const d = await apiGet(ctxPath + '/stats?act=apiClass&classId=' + classId);
            // 卡片（语义配色：人数=blue 用户类、均值/计数=purple 主色、最高分=dark 中性、低分警示=red）
            const c = d.cards;
            const cards = [
                ['参考人数', c.cnt, 'wg-blue'],
                ['平均分', c.avg ?? '-', 'wg-purple'],
                ['最高分', c.max ?? '-', 'wg-dark'],
                ['最低分', c.min ?? '-', (c.min != null && c.min < 60) ? 'wg-red' : 'wg-dark'],
                ['及格率', (c.passRate ?? 0) + '%', statColor(c.passRate ?? 0)],
                ['优秀率', (c.excRate ?? 0) + '%', statColor(c.excRate ?? 0)]
            ];
            document.getElementById('cards').innerHTML = cards.map(function (x) {
                return '<div class="col-md-2 col-6"><div class="wg-stat ' + x[2] + '">'
                    + '<div class="num">' + x[1] + '</div><div class="label">' + x[0] + '</div></div></div>';
            }).join('');
            if (window.wgCountUpAll) window.wgCountUpAll(document.getElementById('cards'));

            // 直方图：渐变圆角柱 + 占比提示
            const el1 = document.getElementById('distChart');
            const m = {};
            d.dist.forEach(function (x) { m[x.range] = x.count; });
            const counts = RANGES.map(function (r) { return m[r] || 0; });
            const totalCnt = counts.reduce(function (a, b) { return a + b; }, 0);
            distChart = wgChart.init(el1);
            if (totalCnt === 0) {
                distChart.clear();
                wgChart.empty(el1, '该班级暂无已发布成绩，发布后即可生成分布');
            } else {
                wgChart.clearEmpty(el1);
                distChart.setOption(Object.assign({
                    tooltip: {
                        trigger: 'axis',
                        axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(32,107,196,.06)' } },
                        formatter: function (ps) {
                            const p = ps[0];
                            const pct = Math.round(p.value * 1000 / totalCnt) / 10;
                            return p.axisValue + ' 分<br/>' + p.marker + '人数：<b>' + p.value + '</b> 人（' + pct + '%）';
                        }
                    },
                    grid: { left: 44, right: 24, top: 40, bottom: 30 },
                    xAxis: {
                        type: 'category', data: RANGES,
                        axisLabel: { fontSize: 11, interval: 0 }
                    },
                    yAxis: {
                        type: 'value', minInterval: 1, name: '人数',
                        nameTextStyle: { color: '#94a3b8', align: 'right', padding: [0, 8, 0, 0] }
                    },
                    series: [{
                        name: '人数', type: 'bar', barWidth: '58%',
                        data: counts.map(function (v, i) {
                            return {
                                value: v,
                                itemStyle: { color: wgChart.vGrad(BAR_TONES[i][0], BAR_TONES[i][1]), borderRadius: [6, 6, 0, 0] }
                            };
                        }),
                        // 空段画淡色轨道 + 0 标注：消除左侧大面积留白、构图重心偏移（评审 t08_bars）
                        showBackground: true,
                        backgroundStyle: { color: 'rgba(134,142,150,.10)', borderRadius: [6, 6, 0, 0] },
                        emphasis: { itemStyle: { shadowBlur: 14, shadowColor: 'rgba(32,107,196,.45)' } },
                        label: {
                            show: true, position: 'top', fontSize: 11, fontWeight: 600, color: '#495057',
                            formatter: '{c}'
                        }
                    }]
                }, wgChart.anim()));
            }

            // 班级画像：四分项均值 + 等级构成
            const p = await apiGet(ctxPath + '/stats?act=apiClassProfile&classId=' + classId);
            const el2 = document.getElementById('stageChart');
            const el3 = document.getElementById('gradeChart');
            stageChart = wgChart.init(el2);
            gradeChart = wgChart.init(el3);
            const gradeTotal = p.grade.reduce(function (a, g) { return a + g.count; }, 0);
            if (gradeTotal === 0) {
                stageChart.clear();
                gradeChart.clear();
                wgChart.empty(el2, '暂无已发布成绩数据');
                wgChart.empty(el3, '暂无已发布成绩数据');
            } else {
                wgChart.clearEmpty(el2);
                wgChart.clearEmpty(el3);
                // 四分项均值：横向渐变圆角条 + 背景轨道
                stageChart.setOption(Object.assign({
                    tooltip: {
                        trigger: 'axis', axisPointer: { type: 'shadow' },
                        formatter: function (ps) {
                            const q = ps[0];
                            return q.marker + q.name + '均值：<b>' + q.value + '</b> 分';
                        }
                    },
                    grid: { left: 64, right: 56, top: 18, bottom: 26 },
                    xAxis: { type: 'value', max: 100, axisLabel: { formatter: '{value} 分' } },
                    yAxis: {
                        type: 'category', data: ['平时', '期中', '实验', '期末'],
                        axisLabel: { color: isDark ? '#e2e8f0' : '#334155', fontWeight: 600, fontSize: 13 }
                    },
                    series: [{
                        name: '班级均值', type: 'bar', barWidth: 16,
                        data: p.stageAvg.map(function (v, i) {
                            const tones = [['#63e6be', '#0ca678'], ['#74c0fc', '#206bc4'],
                                           ['#b197fc', '#6741d9'], ['#ffc078', '#f76707']];
                            return { value: v, itemStyle: { color: wgChart.hGrad(tones[i][0], tones[i][1]) } };
                        }),
                        showBackground: true,
                        backgroundStyle: { color: 'rgba(32,107,196,.08)', borderRadius: 8 },
                        itemStyle: { borderRadius: 8 },
                        label: {
                            show: true, position: 'right', fontSize: 12, fontWeight: 700,
                            color: isDark ? '#e2e8f0' : '#1e5bb8', formatter: '{c} 分'
                        }
                    }]
                }, wgChart.anim()));
                // 等级构成：圆角扇区环形图 + 中心总数 + rich 标签
                gradeChart.setOption(Object.assign({
                    tooltip: {
                        trigger: 'item',
                        formatter: function (it) { return it.marker + it.name + ' 级<br/>人数：<b>' + it.value + '</b>（' + it.percent + '%）'; }
                    },
                    legend: { bottom: 2, itemWidth: 12, itemHeight: 12 },
                    title: {
                        text: String(gradeTotal), subtext: '已发布人数', left: 'center', top: '33%',
                        textStyle: { fontSize: 26, fontWeight: 700, color: isDark ? '#e2e8f0' : '#1e293b' },
                        subtextStyle: { fontSize: 12, color: '#94a3b8' }
                    },
                    series: [{
                        name: '等级构成', type: 'pie', radius: ['48%', '70%'], center: ['50%', '46%'],
                        itemStyle: { borderRadius: 8, borderColor: ringBorder, borderWidth: 2 },
                        label: {
                            formatter: '{lv|{b} 级}\n{vc|{c} 人 · {d}%}',
                            rich: {
                                lv: { fontSize: 12, fontWeight: 700, color: isDark ? '#e2e8f0' : '#495057', lineHeight: 18 },
                                vc: { fontSize: 11, color: '#94a3b8', lineHeight: 16 }
                            }
                        },
                        labelLine: { length: 10, length2: 12, lineStyle: { color: '#adb5bd' } },
                        emphasis: {
                            scale: true, scaleSize: 6,
                            itemStyle: { shadowBlur: 16, shadowColor: 'rgba(15,23,42,.3)' }
                        },
                        data: p.grade.map(function (g) {
                            return { name: g.level, value: g.count, itemStyle: { color: GRADE_COLORS[g.level] || '#868e96' } };
                        })
                    }]
                }, wgChart.anim()));
            }
        } catch (e) {
            if (window.wgToast) wgToast(e.message || '统计数据加载失败', 'error');
        }
    }

    window.addEventListener('resize', function () {
        [distChart, stageChart, gradeChart].forEach(function (ch) { ch && ch.resize(); });
    });
    document.addEventListener('DOMContentLoaded', load);
</script>

<jsp:include page="../common/footer.jsp"/>
