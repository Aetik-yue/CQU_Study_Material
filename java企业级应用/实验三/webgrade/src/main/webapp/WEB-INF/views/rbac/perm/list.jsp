<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 权限管理（ADMIN）：权限树 + 新增/删除 --%>
<jsp:include page="../../common/header.jsp">
    <jsp:param name="title" value="权限管理"/>
</jsp:include>

<div class="row g-4">
    <div class="col-lg-4">
        <div class="wg-card p-3">
            <h6 class="fw-bold mb-3">新增权限</h6>
            <form method="post" action="${ctx}/admin/permissions">
                <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                <input type="hidden" name="act" value="save">
                <div class="mb-2"><input class="form-control form-control-sm" name="permissionName" placeholder="权限名称" required></div>
                <div class="mb-2"><input class="form-control form-control-sm" name="permissionCode" placeholder="权限码 如 course:create" required></div>
                <div class="mb-2">
                    <select class="form-select form-select-sm" name="permissionType">
                        <option value="MENU">MENU（菜单，path 即 URL）</option>
                        <option value="OPERATION">OPERATION（操作码）</option>
                        <option value="RESOURCE">RESOURCE</option>
                    </select>
                </div>
                <div class="mb-2"><label class="form-label small mb-1">父权限 id（0=顶级）</label>
                    <input class="form-control form-control-sm" name="parentId" placeholder="父权限 id（0=顶级）" value="0"></div>
                <div class="mb-2"><input class="form-control form-control-sm" name="path" placeholder="菜单路径 如 /courses"></div>
                <div class="mb-3"><label class="form-label small mb-1">排序（数字越小越靠前）</label>
                    <input class="form-control form-control-sm" name="sortOrder" placeholder="排序" value="0"></div>
                <button class="btn btn-sm btn-primary w-100">创建权限</button>
            </form>
        </div>
    </div>

    <div class="col-lg-8">
        <div class="wg-card p-3">
            <h6 class="fw-bold mb-3">权限树</h6>
            <c:forEach var="g" items="${permTree}">
                <div class="border-bottom py-2">
                    <div class="d-flex justify-content-between">
                        <b>${g.permissionName}</b>
                        <span class="small text-secondary font-monospace">${g.permissionCode} · #${g.id}</span>
                    </div>
                    <c:forEach var="p" items="${g.children}">
                        <div class="d-flex justify-content-between align-items-center ps-4 py-1">
                            <span class="small">
                                ${p.permissionType == 'MENU' ? '<i class="ti ti-list-check"></i>' : '<i class="ti ti-key"></i>'} ${p.permissionName}
                                <span class="badge ${p.permissionType == 'MENU' ? 'bg-info text-dark' : 'bg-secondary'}">${p.permissionType}</span>
                                <span class="text-secondary font-monospace">${p.permissionCode}</span>
                                <c:if test="${!empty p.path}"><span class="text-primary">${p.path}</span></c:if>
                            </span>
                            <form class="wg-confirm" method="post" action="${ctx}/admin/permissions"
                                  data-msg="确认删除权限 ${p.permissionName}？">
                                <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                                <input type="hidden" name="act" value="delete">
                                <input type="hidden" name="id" value="${p.id}">
                                <button class="btn btn-sm btn-outline-danger">删除</button>
                            </form>
                        </div>
                    </c:forEach>
                </div>
            </c:forEach>
        </div>
    </div>
</div>

<jsp:include page="../../common/footer.jsp"/>
