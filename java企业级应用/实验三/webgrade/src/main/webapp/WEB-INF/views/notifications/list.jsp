<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%-- 通知中心：列表 + 已读操作 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="通知中心"/>
</jsp:include>

<div class="wg-card p-3">
    <div class="d-flex align-items-center mb-3">
        <h6 class="fw-bold mb-0"><i class="ti ti-bell"></i> 站内通知</h6>
        <%-- 空态下禁用（评审：暂无通知时「全部标为已读」仍可点） --%>
        <form class="ms-auto" method="post" action="${ctx}/notifications">
            <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
            <input type="hidden" name="act" value="markAllRead">
            <button class="btn btn-sm btn-outline-secondary" ${empty page.rows ? 'disabled' : ''}>全部标为已读</button>
        </form>
    </div>

    <c:forEach var="n" items="${page.rows}">
        <div class="d-flex gap-3 border-bottom py-3 ${n.read ? 'opacity-75' : ''}">
            <div style="font-size:1.4rem;">
                <c:choose>
                    <c:when test="${n.notifyType == 'WARN'}"><i class="ti ti-alert-triangle text-warning"></i></c:when>
                    <c:when test="${n.notifyType == 'SUCCESS'}"><i class="ti ti-circle-check text-success"></i></c:when>
                    <c:otherwise><i class="ti ti-bell text-primary"></i></c:otherwise>
                </c:choose>
            </div>
            <div class="flex-grow-1">
                <div class="fw-semibold ${n.read ? '' : ''}">
                    ${n.title}
                    <c:if test="${!n.read}"><span class="badge bg-danger ms-1">未读</span></c:if>
                    <span class="badge bg-secondary-subtle text-secondary-emphasis ms-1">${n.notifyType}</span>
                </div>
                <div class="small text-secondary mt-1">${n.content}</div>
                <%-- ISO 时间截为 MM-dd HH:mm:ss（与运行监控/审计页统一） --%>
                <div class="small text-secondary mt-1"><i class="ti ti-clock"></i> ${fn:replace(fn:substring(n.createTime, 5, 19), 'T', ' ')}</div>
            </div>
            <div>
                <c:if test="${!n.read}">
                    <form method="post" action="${ctx}/notifications">
                        <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                        <input type="hidden" name="act" value="markRead">
                        <input type="hidden" name="id" value="${n.id}">
                        <button class="btn btn-sm btn-outline-primary">已读</button>
                    </form>
                </c:if>
            </div>
        </div>
    </c:forEach>
    <c:if test="${empty page.rows}">
        <div class="text-center text-secondary py-5">
            <i class="ti ti-bell" style="font-size:2.6rem; display:block; opacity:.5; margin-bottom:8px;"></i>
            暂无通知 — 成绩发布、预警等系统事件会在这里提醒你
        </div>
    </c:if>

    <jsp:include page="../common/pagination.jsp"/>
</div>

<jsp:include page="../common/footer.jsp"/>
