<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 角色管理（ADMIN）：角色列表 + 权限树分配 --%>
<jsp:include page="../../common/header.jsp">
    <jsp:param name="title" value="角色管理"/>
</jsp:include>

<div class="row g-4">
    <div class="col-lg-4">
        <div class="wg-card p-3">
            <h6 class="fw-bold mb-3">角色列表</h6>
            <form method="post" action="${ctx}/admin/roles" class="mb-3">
                <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                <input type="hidden" name="act" value="save">
                <div class="row g-2">
                    <div class="col-6"><input class="form-control form-control-sm" name="roleName" placeholder="角色名" required></div>
                    <div class="col-6"><input class="form-control form-control-sm" name="roleCode" placeholder="编码" required></div>
                </div>
                <input class="form-control form-control-sm mt-2" name="description" placeholder="描述">
                <button class="btn btn-sm btn-primary mt-2 w-100">新增角色</button>
            </form>
            <c:forEach var="r" items="${roles}">
                <div class="d-flex justify-content-between align-items-center border-bottom py-2">
                    <%-- 点击角色行定位并高亮右侧对应权限卡（评审：行级选中指示） --%>
                    <div style="cursor:pointer;" onclick="location.hash='roleCard${r.id}'" title="定位到该角色的权限面板">
                        <b>${r.roleName}</b>
                        <span class="badge bg-secondary ms-1">${r.roleCode}</span>
                        <div class="small text-secondary">${r.description}</div>
                    </div>
                    <form class="wg-confirm" method="post" action="${ctx}/admin/roles"
                          data-msg="确认删除角色 ${r.roleName}？将解除其全部权限与用户绑定。">
                        <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                        <input type="hidden" name="act" value="delete">
                        <input type="hidden" name="id" value="${r.id}">
                        <button class="btn btn-sm btn-outline-danger">删除</button>
                    </form>
                </div>
            </c:forEach>
        </div>
    </div>

    <div class="col-lg-8">
        <c:forEach var="r" items="${roles}">
            <div class="wg-card p-3 mb-3" id="roleCard${r.id}">
                <h6 class="fw-bold"><i class="ti ti-shield"></i> ${r.roleName} 的权限</h6>
                <form method="post" action="${ctx}/admin/roles">
                    <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                    <input type="hidden" name="act" value="assignPerms">
                    <input type="hidden" name="id" value="${r.id}">
                    <div class="row">
                        <c:forEach var="group" items="${permTree}">
                            <div class="col-md-3 col-6 mb-2">
                                <div class="fw-semibold small text-secondary">${group.permissionName}</div>
                                <c:forEach var="p" items="${group.children}">
                                    <div class="form-check">
                                        <%-- 按角色-权限关联表回显勾选（rolePermIds 由 RoleServlet 注入） --%>
                                        <input class="form-check-input" type="checkbox" name="permIds"
                                               value="${p.id}" id="p${r.id}_${p.id}"
                                               ${rolePermIds[r.id].contains(p.id) ? 'checked' : ''}>
                                        <label class="form-check-label small" for="p${r.id}_${p.id}">
                                            ${p.permissionName}
                                            <c:if test="${p.permissionType == 'MENU'}"><span class="badge bg-info text-dark">菜单</span></c:if>
                                        </label>
                                    </div>
                                </c:forEach>
                            </div>
                        </c:forEach>
                    </div>
                    <button class="btn btn-sm btn-primary">保存 ${r.roleName} 的权限</button>
                </form>
            </div>
        </c:forEach>
    </div>
</div>

<jsp:include page="../../common/footer.jsp"/>
