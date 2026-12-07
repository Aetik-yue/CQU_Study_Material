<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%-- 审计日志（ADMIN）：多条件筛选 + 分页 --%>
<jsp:include page="../../common/header.jsp">
    <jsp:param name="title" value="审计日志"/>
</jsp:include>

<form class="d-flex gap-2 mb-3" method="get" action="${ctx}/admin/audit">
    <input type="text" class="form-control form-control-sm" name="username" placeholder="操作人"
           value="${qUsername}" style="width: 150px;">
    <select class="form-select form-select-sm" name="module" style="width: 150px;">
        <option value="">全部模块</option>
        <c:forEach var="m" items="${['认证','访问','鉴权','安全','用户','角色','权限','成绩','学生','教师','课程','教学班','选课','任务','成绩导入']}">
            <option value="${m}" ${qModule == m ? 'selected' : ''}>${m}</option>
        </c:forEach>
    </select>
    <select class="form-select form-select-sm" name="result" style="width: 130px;">
        <option value="">全部结果</option>
        <option value="SUCCESS" ${qResult == 'SUCCESS' ? 'selected' : ''}>SUCCESS</option>
        <option value="FAILURE" ${qResult == 'FAILURE' ? 'selected' : ''}>FAILURE</option>
    </select>
    <button class="btn btn-sm btn-outline-primary"><i class="ti ti-filter"></i> 筛选</button>
    <%-- 前端轮询（通知红点心跳）默认隐藏，可一键显示（评审：apiUnread 刷屏淹没真实操作） --%>
    <a class="btn btn-sm btn-outline-secondary" href="${ctx}/admin/audit${empty param.poll ? '?poll=1' : ''}"
       title="通知红点心跳每分钟产生一条 GET 访问记录">
        <i class="ti ${empty param.poll ? 'ti-eye' : 'ti-eye-off'}"></i> ${empty param.poll ? '显示轮询记录' : '隐藏轮询记录'}</a>
</form>

<div class="wg-card p-3">
    <table class="table wg-table table-hover align-middle">
        <thead><tr><th>时间</th><th>操作人</th><th>模块</th><th>操作</th><th>对象</th>
            <th>结果</th><th>耗时</th><th>失败原因/详情</th></tr></thead>
        <tbody>
        <c:forEach var="a" items="${page.rows}">
            <tr>
                <%-- ISO 时间截为 MM-dd HH:mm:ss（与运行监控页统一，评审：ISO 裸格式断词换行） --%>
                <td class="small text-secondary font-monospace text-nowrap">${fn:replace(fn:substring(a.createTime, 5, 19), 'T', ' ')}</td>
                <td>${a.username}</td>
                <td><span class="badge bg-secondary">${a.module}</span></td>
                <td class="font-monospace small">${a.operation}</td>
                <td class="small" style="max-width:200px; overflow:hidden; text-overflow:ellipsis;">${empty a.targetObject ? '—' : a.targetObject}</td>
                <td>${a.result == 'SUCCESS' ? '<span class="badge bg-success">SUCCESS</span>' : '<span class="badge bg-danger">FAILURE</span>'}</td>
                <td class="small">${a.durationMs}ms</td>
                <td class="small ${empty a.errorMessage ? 'text-secondary' : 'text-danger'}">${empty a.errorMessage ? '—' : a.errorMessage}</td>
            </tr>
        </c:forEach>
        <c:if test="${empty page.rows}"><tr><td colspan="8" class="text-center text-secondary py-4">暂无审计记录</td></tr></c:if>
        </tbody>
    </table>
    <jsp:include page="../../common/pagination.jsp"/>
</div>

<jsp:include page="../../common/footer.jsp"/>
