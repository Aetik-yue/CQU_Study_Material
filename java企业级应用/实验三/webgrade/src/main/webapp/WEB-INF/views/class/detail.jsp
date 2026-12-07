<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%-- 教学班详情：选课名单 + 成绩模块入口 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="教学班详情"/>
</jsp:include>

<nav aria-label="breadcrumb">
    <ol class="breadcrumb small">
        <li class="breadcrumb-item"><a href="${ctx}/classes">教学班管理</a></li>
        <li class="breadcrumb-item active">${clazz.className}</li>
    </ol>
</nav>

<div class="row g-3 mb-3">
    <div class="col-md-3"><div class="wg-stat wg-blue"><div class="num">${clazz.courseName}</div><div class="label">课程</div></div></div>
    <div class="col-md-3"><div class="wg-stat wg-green"><div class="num">${clazz.teacherName}</div><div class="label">任课教师 · ${clazz.term}</div></div></div>
    <div class="col-md-3"><div class="wg-stat wg-orange"><div class="num">${fn:length(rows)}</div><div class="label">已选人数</div></div></div>
    <div class="col-md-3"><div class="wg-stat wg-purple"><div class="num">${clazz.capacity}</div><div class="label">容量</div></div></div>
</div>

<div class="d-flex gap-2 mb-3">
    <a class="btn btn-sm btn-primary" href="${ctx}/scores?act=edit&classId=${clazz.id}"><i class="ti ti-pencil"></i> 成绩录入</a>
    <a class="btn btn-sm btn-outline-primary" href="${ctx}/scores?act=import&classId=${clazz.id}"><i class="ti ti-upload"></i> 批量导入</a>
    <a class="btn btn-sm btn-outline-success" href="${ctx}/stats?act=class&classId=${clazz.id}"><i class="ti ti-chart-bar"></i> 成绩统计</a>
    <a class="btn btn-sm btn-outline-secondary" href="${ctx}/scores?act=exportXls&classId=${clazz.id}"><i class="ti ti-download"></i> 导出Excel</a>
</div>

<div class="wg-card p-3">
    <h6 class="fw-bold mb-3">选课名单</h6>
    <table class="table wg-table table-hover align-middle">
        <thead><tr><th>#</th><th>学号</th><th>姓名</th><th>行政班</th></tr></thead>
        <tbody>
        <c:forEach var="r" items="${rows}" varStatus="st">
            <tr>
                <td>${st.index + 1}</td>
                <td class="font-monospace">${r.sno()}</td>
                <td>${r.studentName()}</td>
                <td>${r.adminClass()}</td>
            </tr>
        </c:forEach>
        <c:if test="${empty rows}"><tr><td colspan="4" class="text-center text-secondary py-4">暂无选课学生</td></tr></c:if>
        </tbody>
    </table>
</div>

<jsp:include page="../common/footer.jsp"/>
