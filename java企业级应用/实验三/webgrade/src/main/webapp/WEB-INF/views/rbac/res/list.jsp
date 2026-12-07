<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 资源管理（ADMIN）--%>
<jsp:include page="../../common/header.jsp">
    <jsp:param name="title" value="资源管理"/>
</jsp:include>

<div class="d-flex gap-2 align-items-center mb-3">
    <form class="d-flex gap-2" method="get" action="${ctx}/admin/resources">
        <input type="text" class="form-control form-control-sm" name="keyword" placeholder="资源名/编码"
               value="${keyword}" style="width: 200px;">
        <button class="btn btn-sm btn-outline-primary"><i class="ti ti-search"></i></button>
    </form>
    <button class="btn btn-sm btn-primary ms-auto" data-bs-toggle="modal" data-bs-target="#newModal"><i class="ti ti-plus"></i> 新增资源</button>
</div>

<div class="wg-card p-3">
    <table class="table wg-table table-hover align-middle">
        <thead><tr><th>#</th><th>资源名</th><th>编码</th><th>类型</th><th>路径</th><th>描述</th><th class="text-end">操作</th></tr></thead>
        <tbody>
        <c:forEach var="r" items="${page.rows}">
            <tr>
                <td>${r.id}</td>
                <td>${r.resourceName}</td>
                <td class="font-monospace small">${r.resourceCode}</td>
                <td><span class="badge bg-secondary">${r.resourceType}</span></td>
                <td class="small font-monospace">${r.resourcePath}</td>
                <td class="small text-secondary">${r.description}</td>
                <td class="text-end">
                    <form class="d-inline wg-confirm" method="post" action="${ctx}/admin/resources" data-msg="确认删除资源 ${r.resourceName}？">
                        <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                        <input type="hidden" name="act" value="delete">
                        <input type="hidden" name="id" value="${r.id}">
                        <button class="btn btn-sm btn-outline-danger">删除</button>
                    </form>
                </td>
            </tr>
        </c:forEach>
        </tbody>
    </table>
    <jsp:include page="../../common/pagination.jsp"/>
</div>

<div class="modal fade" id="newModal" tabindex="-1">
    <div class="modal-dialog">
        <form class="modal-content" method="post" action="${ctx}/admin/resources">
            <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
            <input type="hidden" name="act" value="save">
            <div class="modal-header"><h5 class="modal-title">新增资源</h5>
                <button type="button" class="btn-close" data-bs-dismiss="modal"></button></div>
            <div class="modal-body">
                <div class="mb-3"><label class="form-label">资源名 *</label>
                    <input class="form-control" name="resourceName" required></div>
                <div class="mb-3"><label class="form-label">编码 *</label>
                    <input class="form-control" name="resourceCode" required></div>
                <div class="mb-3"><label class="form-label">类型</label>
                    <select class="form-select" name="resourceType">
                        <option>MENU</option><option>API</option><option>FILE</option><option>DATA</option>
                    </select></div>
                <div class="mb-3"><label class="form-label">路径</label>
                    <input class="form-control" name="resourcePath"></div>
                <div class="mb-3"><label class="form-label">描述</label>
                    <input class="form-control" name="description"></div>
            </div>
            <div class="modal-footer">
                <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">取消</button>
                <button type="submit" class="btn btn-primary">创建</button>
            </div>
        </form>
    </div>
</div>

<jsp:include page="../../common/footer.jsp"/>
