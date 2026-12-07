<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 我的成绩（学生端）：已发布成绩单 + 四分项雷达图 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="我的成绩"/>
</jsp:include>

<div class="wg-card p-3 mb-4">
    <h6 class="fw-bold mb-3"><i class="ti ti-file-text"></i> 已发布成绩单</h6>
    <table class="table wg-table table-hover align-middle">
        <thead>
        <tr><th>教学班</th><th>平时</th><th>期中</th><th>实验</th><th>期末</th>
            <th>总分</th><th>等级</th><th>能力画像</th></tr>
        </thead>
        <tbody>
        <c:forEach var="s" items="${rows}">
            <tr>
                <%-- 中文班名不用 font-monospace（等宽栈中文回退点阵字体，评审 s15） --%>
                <td>${s.className}</td>
                <td>${s.ordinary}</td>
                <td>${s.mid}</td>
                <td>${s.experiment}</td>
                <td>${s.finalExam}</td>
                <td class="fw-bold ${s.total < 60 ? 'text-danger' : 'text-success'}">${s.total}</td>
                <%-- 等级徽章语义色（与成绩编辑页统一映射）：A绿/B蓝/C黄/D橙/F红 --%>
                <td><span class="badge ${s.gradeLevel == 'A' ? 'bg-success' : s.gradeLevel == 'B' ? 'bg-primary' : s.gradeLevel == 'C' ? 'bg-warning text-dark' : s.gradeLevel == 'D' ? 'bg-orange' : 'bg-danger'}">${s.gradeLevel}</span></td>
                <td>
                    <button class="btn btn-sm btn-outline-primary"
                            onclick="showRadar(${s.classId}, ${studentId}, '${s.className}', '${s.total}', '${s.gradeLevel}')"><i class="ti ti-chart-line"></i> 综合画像</button>
                </td>
            </tr>
        </c:forEach>
        <c:if test="${empty rows}"><tr><td colspan="8" class="text-center text-secondary py-4">暂无已发布成绩</td></tr></c:if>
        </tbody>
    </table>
</div>

<div class="modal fade" id="radarModal" tabindex="-1">
    <div class="modal-dialog modal-lg modal-dialog-centered">
        <div class="modal-content">
            <div class="modal-header py-2">
                <h5 class="modal-title fs-6" id="radarTitle">综合素质画像</h5>
                <button type="button" class="btn-close" data-bs-dismiss="modal"></button>
            </div>
            <%-- 高度 320→380：让已配置的 bottom 图例与第六个轴名（期末）完整可见（评审 s17/s22） --%>
            <div class="modal-body py-2"><div id="radarChart" style="height: 380px;"></div></div>
        </div>
    </div>
</div>

<style>
    /* 雷达弹窗层次：投影 + 细描边，弹窗与遮罩边界分明（评审：与遮罩糊成一片） */
    #radarModal .modal-content {
        box-shadow: 0 24px 64px -16px rgba(2, 6, 23, .55), 0 0 0 1px rgba(148, 163, 184, .22);
    }
</style>

<script src="${ctx}/static/lib/echarts.min.js"></script>
<script>
    let radarInstance = null;

    async function showRadar(classId, studentId, name, total, grade) {
        const d = await apiGet(ctxPath + '/stats?act=apiRadar&classId=' + classId + '&studentId=' + studentId);
        const pct = d.student && d.student.length === 6 ? d.student[5] : null;
        document.getElementById('radarTitle').innerHTML =
            '综合素质画像 · ' + name
            + (total ? '　<span class="badge bg-primary">综合 ' + total + '</span>' : '')
            + (grade ? '　<span class="badge bg-success">等级 ' + grade + '</span>' : '')
            + (pct != null ? '　<span class="badge bg-info">超越 ' + pct + '% 同学</span>' : '');

        const modalEl = document.getElementById('radarModal');
        // 弹窗搬移到 body：脱离 .wg-content（入场动画带 transform，会改变 fixed 定位基准），
        // 保证弹窗与遮罩都以视口为定位基准、盖满全屏（评审：遮罩未盖住页脚）
        document.body.appendChild(modalEl);
        // 监听 shown.bs.modal（入场动画完全结束后）再渲染图表，
        // 替代原 setTimeout(300)——避免截图/首帧撞上 280ms 入场动画导致半透明（评审 s17/s22 像素取证）
        modalEl.addEventListener('shown.bs.modal', function () { renderRadar(d); }, { once: true });
        bootstrap.Modal.getOrCreateInstance(modalEl).show();
    }

    function renderRadar(d) {
        const el = document.getElementById('radarChart');
        // 重复打开先销毁旧实例，避免 canvas 叠加与内存泄漏
        if (radarInstance) { radarInstance.dispose(); radarInstance = null; }
        const chart = echarts.init(el, 'wg');
        radarInstance = chart;
        const isDark = document.documentElement.getAttribute('data-bs-theme') === 'dark';
        const hasData = d.student && d.student.some(v => v != null && v > 0);
        if (!hasData) {
            wgChart.empty(el, '暂无成绩数据，发布后即可生成画像');
            return;
        }
        wgChart.clearEmpty(el);
        chart.setOption(Object.assign({
            backgroundColor: 'transparent',
            tooltip: {
                trigger: 'item',
                formatter: function (ps) {
                    const lines = d.indicators.map(function (ind, i) {
                        const v = ps.value[i];
                        return ind + '：<b>' + (v == null ? '-' : v) + '</b>';
                    });
                    return ps.marker + ps.name + '<br/>' + lines.join('<br/>');
                }
            },
            legend: { bottom: 0, data: ['我的六维画像', '班级平均'] },
            radar: {
                indicator: d.indicators.map(i => ({ name: i, max: 100 })),
                splitNumber: 5,
                shape: 'polygon',
                // 62%→55%：给底部图例与“期末”轴名留出空间（评审：radius 62% 时两者被挤出画布）
                radius: '55%',
                center: ['50%', '46%'],
                axisName: {
                    color: isDark ? '#e2e8f0' : '#334155', fontSize: 12, fontWeight: 600,
                    backgroundColor: isDark ? 'rgba(30,41,59,.7)' : 'rgba(241,245,249,.9)',
                    borderColor: isDark ? 'rgba(148,163,184,.35)' : 'rgba(203,213,225,.9)',
                    borderWidth: 1, borderRadius: 4, padding: [3, 6]
                },
                axisLine: { lineStyle: { color: isDark ? 'rgba(148,163,184,.30)' : 'rgba(148,163,184,.45)' } },
                splitLine: { lineStyle: { color: isDark ? 'rgba(148,163,184,.25)' : 'rgba(148,163,184,.40)' } },
                splitArea: {
                    areaStyle: { color: isDark
                        ? ['rgba(32,107,196,.07)', 'rgba(32,107,196,.02)']
                        : ['rgba(32,107,196,.03)', 'rgba(32,107,196,.08)'] }
                }
            },
            series: [{
                type: 'radar',
                emphasis: { focus: 'series' },
                data: [
                    { name: '我的六维画像', value: d.student,
                      areaStyle: { color: wgChart.rGrad('rgba(32,107,196,.42)', 'rgba(32,107,196,.06)') },
                      lineStyle: { width: 2.5, color: '#206bc4',
                                   shadowColor: 'rgba(32,107,196,.55)', shadowBlur: 8 },
                      symbol: 'circle', symbolSize: 7,
                      itemStyle: { color: '#206bc4', borderColor: '#fff', borderWidth: 1.5 },
                      label: { show: true, fontSize: 12, fontWeight: 600,
                               color: isDark ? '#74c0fc' : '#1e5bb8',
                               formatter: v => v.value == null ? '' : v.value } },
                    { name: '班级平均', value: d.classAvg,
                      lineStyle: { type: 'dashed', width: 2, color: '#f76707' },
                      symbol: 'none',
                      itemStyle: { color: '#f76707' },
                      areaStyle: { opacity: .06, color: '#f76707' } }
                ]
            }]
        }, wgChart.anim()));
        // 弹窗刚展示完容器尺寸已定，resize 一次确保画布铺满
        chart.resize();
    }
</script>

<jsp:include page="../common/footer.jsp"/>
