<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 教师管理 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="教师管理"/>
</jsp:include>

<div class="d-flex flex-wrap gap-2 align-items-center mb-3">
    <form class="d-flex gap-2" method="get" action="${ctx}/teachers">
        <input type="text" class="form-control form-control-sm" name="keyword" placeholder="工号/姓名"
               value="${keyword}" style="width: 200px;">
        <button class="btn btn-sm btn-outline-primary"><i class="ti ti-search"></i> 搜索</button>
    </form>
    <div class="ms-auto">
        <%-- 单一入口：只由 wgEdit(0) 打开弹窗（data-bs-toggle + onclick 双触发会 toggle 两次） --%>
        <button class="btn btn-sm btn-primary"
                onclick="wgEdit(0)"><i class="ti ti-plus"></i> 新增教师</button>
    </div>
</div>

<div class="wg-card p-3">
    <table class="table wg-table table-hover align-middle">
        <thead><tr><th>工号</th><th>姓名</th><th>职称</th><th>院系</th><th class="text-end">操作</th></tr></thead>
        <tbody>
        <c:forEach var="t" items="${page.rows}">
            <tr>
                <td class="font-monospace">${t.tno}</td>
                <td>${t.name}</td>
                <td>${t.title}</td>
                <td>${t.dept}</td>
                <td class="text-end">
                    <button class="btn btn-sm btn-outline-secondary"
                            onclick='wgEdit(${t.id}, "${t.tno}", "${t.name}", "${t.title}", "${t.dept}")'>编辑</button>
                    <form class="d-inline wg-confirm" method="post" action="${ctx}/teachers" data-msg="确认删除教师 ${t.name}？">
                        <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                        <input type="hidden" name="act" value="delete">
                        <input type="hidden" name="id" value="${t.id}">
                        <button class="btn btn-sm btn-outline-danger">删除</button>
                    </form>
                </td>
            </tr>
        </c:forEach>
        <c:if test="${empty page.rows}"><tr><td colspan="5" class="text-center text-secondary py-4">暂无数据</td></tr></c:if>
        </tbody>
    </table>
    <jsp:include page="../common/pagination.jsp"/>
</div>

<div class="modal fade" id="editModal" tabindex="-1">
    <div class="modal-dialog">
        <form class="modal-content" method="post" action="${ctx}/teachers" id="editForm">
            <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
            <input type="hidden" name="id" id="f_id">
            <div class="modal-header"><h5 class="modal-title" id="editTitle">新增教师</h5>
                <button type="button" class="btn-close" data-bs-dismiss="modal"></button></div>
            <div class="modal-body">
                <div class="row g-3">
                    <div class="col-6"><label class="form-label">工号 *</label>
                        <input class="form-control" name="tno" id="f_tno" required></div>
                    <div class="col-6"><label class="form-label">姓名 *</label>
                        <input class="form-control" name="name" id="f_name" required></div>
                    <div class="col-6"><label class="form-label">职称</label>
                        <select class="form-select" name="title" id="f_title">
                            <option>助教</option><option selected>讲师</option><option>副教授</option><option>教授</option>
                        </select></div>
                    <div class="col-6"><label class="form-label">院系</label>
                        <input class="form-control" name="dept" id="f_dept"></div>
                </div>
            </div>
            <div class="modal-footer">
                <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">取消</button>
                <button type="submit" class="btn btn-primary">保存</button>
            </div>
        </form>
    </div>
</div>

<script>
    function wgEdit(id, tno, name, title, dept) {
        document.getElementById('editTitle').textContent = id === 0 ? '新增教师' : '编辑教师';
        document.getElementById('editForm').action = ctxPath + '/teachers?act=' + (id === 0 ? 'save' : 'update');
        document.getElementById('f_id').value = id;
        document.getElementById('f_tno').value = tno || '';
        document.getElementById('f_name').value = name || '';
        document.getElementById('f_title').value = title || '讲师';
        document.getElementById('f_dept').value = dept || '';
        // 复用同一实例，避免重复创建 backdrop 导致页面点击被遮罩拦截
        bootstrap.Modal.getOrCreateInstance(document.getElementById('editModal')).show();
    }
</script>

<jsp:include page="../common/footer.jsp"/>
