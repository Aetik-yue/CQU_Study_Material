<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 学生管理：搜索 + 分页表格 + 新增/编辑 Modal + 删除确认 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="学生管理"/>
</jsp:include>

<div class="d-flex flex-wrap gap-2 align-items-center mb-3">
    <form class="d-flex gap-2" method="get" action="${ctx}/students">
        <input type="text" class="form-control form-control-sm" name="keyword" placeholder="学号/姓名"
               value="${keyword}" style="width: 180px;">
        <input type="text" class="form-control form-control-sm" name="adminClass" placeholder="行政班"
               value="${adminClass}" style="width: 140px;">
        <button class="btn btn-sm btn-outline-primary"><i class="ti ti-search"></i> 搜索</button>
    </form>
    <div class="ms-auto">
        <%-- 单一入口：只由 wgEdit(0) 打开弹窗（data-bs-toggle + onclick 双触发会 toggle 两次） --%>
        <button class="btn btn-sm btn-primary"
                onclick="wgEdit(0)"><i class="ti ti-plus"></i> 新增学生</button>
    </div>
</div>

<div class="wg-card p-3">
    <table class="table wg-table table-hover align-middle">
        <thead>
        <tr>
            <th>学号</th><th>姓名</th><th>性别</th><th>专业</th><th>行政班</th>
            <th>手机号</th><th class="text-end">操作</th>
        </tr>
        </thead>
        <tbody>
        <c:forEach var="s" items="${page.rows}">
            <tr>
                <td class="font-monospace">${s.sno}</td>
                <td>${s.name}</td>
                <td>${s.gender}</td>
                <td>${s.major}</td>
                <td>${s.adminClass}</td>
                <%-- 空值占位（评审：手机号列整列空白） --%>
                <td>${empty s.phone ? '—' : s.phone}</td>
                <td class="text-end">
                    <button class="btn btn-sm btn-outline-secondary" onclick='wgEdit(${s.id}, "${s.sno}", "${s.name}", "${s.gender}", "${s.major}", "${s.adminClass}", "${s.phone}")'>编辑</button>
                    <form class="d-inline wg-confirm" method="post" action="${ctx}/students"
                          data-msg="确认删除学生 ${s.name}？删除后不可恢复。">
                        <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                        <input type="hidden" name="act" value="delete">
                        <input type="hidden" name="id" value="${s.id}">
                        <button class="btn btn-sm btn-outline-danger">删除</button>
                    </form>
                </td>
            </tr>
        </c:forEach>
        <c:if test="${empty page.rows}">
            <tr><td colspan="7" class="text-center text-secondary py-4">暂无数据</td></tr>
        </c:if>
        </tbody>
    </table>
    <jsp:include page="../common/pagination.jsp"/>
</div>

<%-- 新增/编辑 Modal --%>
<div class="modal fade" id="editModal" tabindex="-1">
    <div class="modal-dialog">
        <form class="modal-content" method="post" action="${ctx}/students" id="editForm">
            <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
            <input type="hidden" name="id" id="f_id">
            <div class="modal-header">
                <h5 class="modal-title" id="editTitle">新增学生</h5>
                <button type="button" class="btn-close" data-bs-dismiss="modal"></button>
            </div>
            <div class="modal-body">
                <div class="row g-3">
                    <div class="col-6">
                        <label class="form-label">学号 *</label>
                        <input class="form-control" name="sno" id="f_sno" required>
                    </div>
                    <div class="col-6">
                        <label class="form-label">姓名 *</label>
                        <input class="form-control" name="name" id="f_name" required>
                    </div>
                    <div class="col-6">
                        <label class="form-label">性别</label>
                        <select class="form-select" name="gender" id="f_gender">
                            <option>男</option><option>女</option>
                        </select>
                    </div>
                    <div class="col-6">
                        <label class="form-label">手机号</label>
                        <input class="form-control" name="phone" id="f_phone">
                    </div>
                    <div class="col-6">
                        <label class="form-label">专业</label>
                        <input class="form-control" name="major" id="f_major">
                    </div>
                    <div class="col-6">
                        <label class="form-label">行政班</label>
                        <input class="form-control" name="adminClass" id="f_adminClass">
                    </div>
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
    // 编辑时回填；id=0 为新增（提交到 save，由后端按 id 是否为 0 判断）
    function wgEdit(id, sno, name, gender, major, adminClass, phone) {
        document.getElementById('editTitle').textContent = id === 0 ? '新增学生' : '编辑学生';
        document.getElementById('editForm').action = ctxPath + '/students?act=' + (id === 0 ? 'save' : 'update');
        document.getElementById('f_id').value = id;
        document.getElementById('f_sno').value = sno || '';
        document.getElementById('f_name').value = name || '';
        document.getElementById('f_gender').value = gender || '男';
        document.getElementById('f_major').value = major || '';
        document.getElementById('f_adminClass').value = adminClass || '';
        document.getElementById('f_phone').value = phone || '';
        // 必须复用同一实例：每次 new 都会各自创建一个 backdrop，残留遮罩会拦截全页点击
        bootstrap.Modal.getOrCreateInstance(document.getElementById('editModal')).show();
    }
</script>

<jsp:include page="../common/footer.jsp"/>
