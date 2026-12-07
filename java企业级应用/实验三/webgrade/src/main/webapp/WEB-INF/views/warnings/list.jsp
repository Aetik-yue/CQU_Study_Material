<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%-- 成绩预警名单 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="成绩预警"/>
</jsp:include>

<div class="alert ${empty rows ? 'alert-success' : 'alert-warning'} d-flex align-items-center">
    <div class="me-3" style="font-size:1.6rem;">
        <c:choose>
            <c:when test="${empty rows}"><i class="ti ti-circle-check"></i></c:when>
            <c:otherwise><i class="ti ti-alert-triangle"></i></c:otherwise>
        </c:choose>
    </div>
    <div>
        <b><c:choose><c:when test="${empty rows}">当前无预警学生</c:when><c:otherwise>共 ${fn:length(rows)} 名学生触发预警</c:otherwise></c:choose></b>
        <span class="small d-block">规则：已发布综合成绩 &lt; 60 分；数据范围：教师仅本任教班级。</span>
    </div>
    <c:if test="${!empty rows}">
        <form class="ms-auto" method="post" action="${ctx}/warnings">
            <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
            <input type="hidden" name="act" value="remind">
            <button class="btn btn-sm btn-warning"><i class="ti ti-bell"></i> 一键发送提醒（7天防重发）</button>
        </form>
    </c:if>
</div>

<div class="wg-card p-3">
    <table class="table wg-table table-hover align-middle">
        <thead><tr><th>学号</th><th>学生</th><th>教学班</th><th>平时</th><th>期中</th><th>实验</th><th>期末</th><th>总分</th><th>等级</th></tr></thead>
        <tbody>
        <c:forEach var="s" items="${rows}">
            <tr class="table-danger">
                <td class="font-monospace">${s.studentSno}</td>
                <td>${s.studentName}</td>
                <td>${s.className}</td>
                <td>${s.ordinary}</td><td>${s.mid}</td><td>${s.experiment}</td><td>${s.finalExam}</td>
                <td class="fw-bold text-danger">${s.total}</td>
                <td><span class="badge bg-danger">${s.gradeLevel}</span></td>
            </tr>
        </c:forEach>
        <c:if test="${empty rows}"><tr><td colspan="9" class="text-center text-secondary py-4">无预警记录</td></tr></c:if>
        </tbody>
    </table>
</div>

<jsp:include page="../common/footer.jsp"/>
