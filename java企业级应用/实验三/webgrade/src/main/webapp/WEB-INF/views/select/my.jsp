<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%-- 我的选课（学生）：已选列表 + 选课大厅 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="我的选课"/>
</jsp:include>

<div class="wg-card p-3 mb-4">
    <h6 class="fw-bold mb-3"><i class="ti ti-circle-check"></i> 我已选课程（${fn:length(myRows)}）</h6>
    <table class="table wg-table table-hover align-middle">
        <thead><tr><th>教学班</th><th>状态</th><th class="text-end">操作</th></tr></thead>
        <tbody>
        <c:forEach var="r" items="${myRows}">
            <tr>
                <%-- 中文班名不用 font-monospace（等宽栈中文回退点阵字体，评审 s15「实验」二字形似删除线） --%>
                <td>${r.className()}</td>
                <td><span class="badge bg-secondary">已选择</span></td>
                <td class="text-end">
                    <form class="d-inline wg-confirm" method="post" action="${ctx}/selects"
                          data-msg="确认退选该教学班？成绩已发布后不可退课。">
                        <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                        <input type="hidden" name="act" value="drop">
                        <input type="hidden" name="classId" value="${r.classId()}">
                        <button class="btn btn-sm btn-outline-danger">退课</button>
                    </form>
                </td>
            </tr>
        </c:forEach>
        <c:if test="${empty myRows}"><tr><td colspan="3" class="text-center text-secondary py-4">尚未选课，请从下方选课大厅选择</td></tr></c:if>
        </tbody>
    </table>
</div>

<div class="wg-card p-3">
    <h6 class="fw-bold mb-3"><i class="ti ti-shopping-cart"></i> 选课大厅</h6>
    <div class="row g-3">
        <c:forEach var="c" items="${allClasses}">
            <div class="col-md-4">
                <div class="card h-100 wg-hover-lift">
                    <div class="card-body">
                        <h6 class="card-title fw-bold">${c.className}</h6>
                        <div class="small text-secondary mb-2">
                            <i class="ti ti-book"></i> ${c.courseName}　<i class="ti ti-user"></i> ${c.teacherName}<br>
                            <i class="ti ti-calendar"></i> ${c.term}　<i class="ti ti-users"></i> <span class="${c.selectedCount >= c.capacity ? 'text-danger fw-bold' : ''}">${c.selectedCount}/${c.capacity}</span>
                        </div>
                        <c:choose>
                            <c:when test="${myClassIds.contains(c.id)}">
                                <span class="badge bg-success">已选择</span>
                            </c:when>
                            <c:when test="${c.selectedCount >= c.capacity}">
                                <span class="badge bg-danger">容量已满</span>
                            </c:when>
                            <c:otherwise>
                                <form method="post" action="${ctx}/selects" class="d-inline">
                                    <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                                    <input type="hidden" name="act" value="select">
                                    <input type="hidden" name="classId" value="${c.id}">
                                    <button class="btn btn-sm btn-primary">立即选课</button>
                                </form>
                            </c:otherwise>
                        </c:choose>
                    </div>
                </div>
            </div>
        </c:forEach>
    </div>
</div>

<jsp:include page="../common/footer.jsp"/>
