<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 成绩管理首页：我的任教班级 + 录入进度 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="成绩录入"/>
</jsp:include>

<div class="row g-3">
    <c:forEach var="c" items="${classes}">
        <c:set var="pg" value="${progress[c.id]}"/>
        <div class="col-md-4">
            <div class="card h-100 shadow-sm wg-hover-lift">
                <div class="card-body">
                    <h6 class="fw-bold mb-1">${c.className}</h6>
                    <div class="small text-secondary mb-3">
                        <i class="ti ti-book"></i> ${c.courseName}　<i class="ti ti-user"></i> ${c.teacherName}　<i class="ti ti-calendar"></i> ${c.term}
                    </div>
                    <div class="d-flex justify-content-between small mb-1">
                        <span>录入进度</span>
                        <span class="fw-semibold">${pg[0]}/${pg[1]}</span>
                    </div>
                    <div class="progress mb-3" style="height: 8px;">
                        <div class="progress-bar ${pg[0] >= pg[1] ? 'bg-success' : 'bg-primary'}"
                             style="width: ${pg[1] == 0 ? 0 : pg[0] * 100 / pg[1]}%;"></div>
                    </div>
                    <div class="d-flex gap-2">
                        <a class="btn btn-sm btn-primary" href="${ctx}/scores?act=edit&classId=${c.id}"><i class="ti ti-pencil"></i> 录入/编辑</a>
                        <a class="btn btn-sm btn-outline-secondary" href="${ctx}/scores/import?classId=${c.id}"><i class="ti ti-upload"></i> 导入</a>
                    </div>
                </div>
            </div>
        </div>
    </c:forEach>
    <c:if test="${empty classes}">
        <div class="col-12"><div class="text-center text-secondary py-5">您名下暂无任教教学班，请联系管理员排课</div></div>
    </c:if>
</div>

<jsp:include page="../common/footer.jsp"/>
