<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 异步任务列表（ADMIN） --%>
<jsp:include page="../../common/header.jsp">
    <jsp:param name="title" value="异步任务"/>
</jsp:include>

<div class="wg-card p-3">
    <table class="table wg-table table-hover align-middle">
        <thead>
        <tr><th>#</th><th>类型</th><th>任务名</th><th>状态</th><th>进度</th>
            <th>成功/失败</th><th>发起人</th><th>发起时间</th><th>结果</th></tr>
        </thead>
        <tbody>
        <c:forEach var="t" items="${tasks}">
            <tr>
                <td>${t.id}</td>
                <td><span class="badge bg-info text-dark">${t.taskType}</span></td>
                <td>${t.taskName}</td>
                <td>
                    <span class="badge ${t.status == 'SUCCESS' ? 'bg-success' : t.status == 'FAILED' ? 'bg-danger' : t.status == 'RUNNING' ? 'bg-primary' : 'bg-secondary'}">${t.status}</span>
                </td>
                <td style="min-width:120px;">
                    <div class="progress" style="height:8px;">
                        <div class="progress-bar" style="width:${t.progress}%;"></div>
                    </div>
                </td>
                <td>${t.okRows} / <span class="${t.failRows > 0 ? 'text-danger' : ''}">${t.failRows}</span></td>
                <td>${t.creator}</td>
                <%-- ISO 时间截为 MM-dd HH:mm:ss（与运行监控/审计页统一） --%>
                <td class="small font-monospace text-nowrap">${fn:replace(fn:substring(t.createTime, 5, 19), 'T', ' ')}</td>
                <td class="small ${empty t.resultMsg ? 'text-secondary' : ''}" style="max-width:260px;">${empty t.resultMsg ? '—' : t.resultMsg}</td>
            </tr>
        </c:forEach>
        <c:if test="${empty tasks}">
            <tr><td colspan="9" class="text-center text-secondary py-4">
                <i class="ti ti-clipboard-list" style="font-size:2.2rem; display:block; opacity:.5; margin-bottom:6px;"></i>
                暂无任务 — 发起一次 CSV 成绩导入后，异步任务会出现在这里
            </td></tr>
        </c:if>
        </tbody>
    </table>
</div>

<jsp:include page="../../common/footer.jsp"/>
