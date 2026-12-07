<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 用户管理（ADMIN）--%>
<jsp:include page="../../common/header.jsp">
    <jsp:param name="title" value="用户管理"/>
</jsp:include>

<div class="d-flex gap-2 align-items-center mb-3">
    <form class="d-flex gap-2" method="get" action="${ctx}/admin/users">
        <input type="text" class="form-control form-control-sm" name="keyword" placeholder="用户名/姓名"
               value="${keyword}" style="width: 200px;">
        <button class="btn btn-sm btn-outline-primary"><i class="ti ti-search"></i></button>
    </form>
    <button class="btn btn-sm btn-primary ms-auto" data-bs-toggle="modal" data-bs-target="#newModal"><i class="ti ti-plus"></i> 新增用户</button>
</div>

<div class="wg-card p-3">
    <table class="table wg-table table-hover align-middle">
        <thead><tr><th>#</th><th>用户名</th><th>姓名</th><th>邮箱</th><th>状态</th><th class="text-end">操作</th></tr></thead>
        <tbody>
        <c:forEach var="u" items="${page.rows}">
            <tr>
                <td>${u.id}</td>
                <td class="font-monospace">${u.username}</td>
                <td>${u.realName}</td>
                <%-- 空值占位（评审：邮箱列全空） --%>
                <td class="small">${empty u.email ? '—' : u.email}</td>
                <td>${u.status == 1 ? '<span class="badge bg-success">启用</span>' : '<span class="badge bg-secondary">禁用</span>'}</td>
                <td class="text-end">
                    <%-- 单一入口：只由 openRoles 打开弹窗（避免 data-bs-toggle 与 onclick 双触发） --%>
                    <button class="btn btn-sm btn-outline-primary"
                            onclick="openRoles(${u.id}, '${u.username}')">分配角色</button>
                    <form class="d-inline" method="post" action="${ctx}/admin/users">
                        <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                        <input type="hidden" name="act" value="updateStatus">
                        <input type="hidden" name="id" value="${u.id}">
                        <input type="hidden" name="status" value="${u.status == 1 ? 0 : 1}">
                        <button class="btn btn-sm btn-outline-warning">${u.status == 1 ? '禁用' : '启用'}</button>
                    </form>
                    <form class="d-inline" method="post" action="${ctx}/admin/users">
                        <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                        <input type="hidden" name="act" value="resetPwd">
                        <input type="hidden" name="id" value="${u.id}">
                        <button class="btn btn-sm btn-outline-secondary">重置密码</button>
                    </form>
                    <form class="d-inline wg-confirm" method="post" action="${ctx}/admin/users" data-msg="确认删除用户 ${u.username}？">
                        <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                        <input type="hidden" name="act" value="delete">
                        <input type="hidden" name="id" value="${u.id}">
                        <button class="btn btn-sm btn-outline-danger">删除</button>
                    </form>
                </td>
            </tr>
        </c:forEach>
        </tbody>
    </table>
    <jsp:include page="../../common/pagination.jsp"/>
</div>

<%-- 新增用户 Modal --%>
<div class="modal fade" id="newModal" tabindex="-1">
    <div class="modal-dialog">
        <form class="modal-content" method="post" action="${ctx}/admin/users">
            <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
            <input type="hidden" name="act" value="save">
            <div class="modal-header"><h5 class="modal-title">新增用户</h5>
                <button type="button" class="btn-close" data-bs-dismiss="modal"></button></div>
            <div class="modal-body">
                <div class="row g-3">
                    <div class="col-6"><label class="form-label">用户名 *</label>
                        <input class="form-control" name="username" required></div>
                    <div class="col-6"><label class="form-label">初始密码</label>
                        <input class="form-control" name="password" value="123456"></div>
                    <div class="col-6"><label class="form-label">姓名</label>
                        <input class="form-control" name="realName"></div>
                    <div class="col-6"><label class="form-label">邮箱</label>
                        <input class="form-control" name="email"></div>
                    <div class="col-12">
                        <label class="form-label">角色</label>
                        <c:forEach var="r" items="${roles}">
                            <div class="form-check form-check-inline">
                                <input class="form-check-input" type="checkbox" name="roleIds" value="${r.id}" id="nr${r.id}">
                                <label class="form-check-label" for="nr${r.id}">${r.roleName}</label>
                            </div>
                        </c:forEach>
                    </div>
                </div>
            </div>
            <div class="modal-footer">
                <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">取消</button>
                <button type="submit" class="btn btn-primary">创建</button>
            </div>
        </form>
    </div>
</div>

<%-- 分配角色 Modal --%>
<div class="modal fade" id="roleModal" tabindex="-1">
    <div class="modal-dialog">
        <form class="modal-content" method="post" action="${ctx}/admin/users" id="roleForm">
            <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
            <input type="hidden" name="act" value="assignRoles">
            <input type="hidden" name="id" id="roleUserId">
            <div class="modal-header"><h5 class="modal-title">分配角色：<span id="roleUserName"></span></h5>
                <button type="button" class="btn-close" data-bs-dismiss="modal"></button></div>
            <div class="modal-body">
                <c:forEach var="r" items="${roles}">
                    <div class="form-check">
                        <input class="form-check-input rolechk" type="checkbox" name="roleIds" value="${r.id}" id="rr${r.id}">
                        <label class="form-check-label" for="rr${r.id}">${r.roleName}（${r.roleCode}）</label>
                    </div>
                </c:forEach>
            </div>
            <div class="modal-footer">
                <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">取消</button>
                <button type="submit" class="btn btn-primary">保存</button>
            </div>
        </form>
    </div>
</div>

<script>
    function openRoles(id, name) {
        document.getElementById('roleUserId').value = id;
        document.getElementById('roleUserName').textContent = name;
        document.querySelectorAll('.rolechk').forEach(c => c.checked = false);
        // 复用同一实例，避免重复创建 backdrop 导致页面点击被遮罩拦截
        bootstrap.Modal.getOrCreateInstance(document.getElementById('roleModal')).show();
    }
</script>

<jsp:include page="../../common/footer.jsp"/>
