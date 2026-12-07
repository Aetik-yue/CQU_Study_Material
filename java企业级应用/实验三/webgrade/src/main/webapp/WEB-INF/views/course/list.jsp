<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 课程管理 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="课程管理"/>
</jsp:include>

<div class="d-flex flex-wrap gap-2 align-items-center mb-3">
    <form class="d-flex gap-2" method="get" action="${ctx}/courses">
        <input type="text" class="form-control form-control-sm" name="keyword" placeholder="课程号/课程名"
               value="${keyword}" style="width: 200px;">
        <button class="btn btn-sm btn-outline-primary"><i class="ti ti-search"></i> 搜索</button>
    </form>
    <div class="ms-auto">
        <%-- 单一入口：只由 wgEdit(0) 打开弹窗（data-bs-toggle + onclick 双触发会 toggle 两次） --%>
        <button class="btn btn-sm btn-primary"
                onclick="wgEdit(0)"><i class="ti ti-plus"></i> 新增课程</button>
    </div>
</div>

<div class="wg-card p-3">
    <table class="table wg-table table-hover align-middle">
        <thead><tr><th>课程号</th><th>课程名</th><th>学分</th><th>学时</th><th>类型</th><th class="text-end">操作</th></tr></thead>
        <tbody>
        <c:forEach var="c" items="${page.rows}">
            <tr>
                <td class="font-monospace">${c.courseNo}</td>
                <td>${c.courseName}</td>
                <td>${c.credit}</td>
                <td>${c.hours}</td>
                <td><span class="badge ${c.courseType == '实验' ? 'bg-warning text-dark' : (c.courseType == '选修' ? 'bg-info text-dark' : 'bg-primary')}">${c.courseType}</span></td>
                <td class="text-end">
                    <button class="btn btn-sm btn-outline-secondary"
                            onclick='wgEdit(${c.id}, "${c.courseNo}", "${c.courseName}", "${c.credit}", "${c.hours}", "${c.courseType}")'>编辑</button>
                    <form class="d-inline wg-confirm" method="post" action="${ctx}/courses" data-msg="确认删除课程 ${c.courseName}？">
                        <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                        <input type="hidden" name="act" value="delete">
                        <input type="hidden" name="id" value="${c.id}">
                        <button class="btn btn-sm btn-outline-danger">删除</button>
                    </form>
                </td>
            </tr>
        </c:forEach>
        <c:if test="${empty page.rows}"><tr><td colspan="6" class="text-center text-secondary py-4">暂无数据</td></tr></c:if>
        </tbody>
    </table>
    <jsp:include page="../common/pagination.jsp"/>
</div>

<div class="modal fade" id="editModal" tabindex="-1">
    <div class="modal-dialog">
        <form class="modal-content" method="post" action="${ctx}/courses" id="editForm">
            <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
            <input type="hidden" name="id" id="f_id">
            <div class="modal-header"><h5 class="modal-title" id="editTitle">新增课程</h5>
                <button type="button" class="btn-close" data-bs-dismiss="modal"></button></div>
            <div class="modal-body">
                <div class="row g-3">
                    <div class="col-6"><label class="form-label">课程号 *</label>
                        <input class="form-control" name="courseNo" id="f_courseNo" required></div>
                    <div class="col-6"><label class="form-label">课程名 *</label>
                        <input class="form-control" name="courseName" id="f_courseName" required></div>
                    <div class="col-4"><label class="form-label">学分</label>
                        <input class="form-control" name="credit" id="f_credit" value="2.0"></div>
                    <div class="col-4"><label class="form-label">学时</label>
                        <input class="form-control" name="hours" id="f_hours" value="32"></div>
                    <div class="col-4"><label class="form-label">类型</label>
                        <select class="form-select" name="courseType" id="f_courseType">
                            <option>必修</option><option>选修</option><option>实验</option>
                        </select></div>
                </div>
                <div class="form-text">类型为"实验"的课程自动使用实验课权重策略（实验 40%）计算总分。</div>
            </div>
            <div class="modal-footer">
                <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">取消</button>
                <button type="submit" class="btn btn-primary">保存</button>
            </div>
        </form>
    </div>
</div>

<script>
    function wgEdit(id, courseNo, courseName, credit, hours, courseType) {
        document.getElementById('editTitle').textContent = id === 0 ? '新增课程' : '编辑课程';
        document.getElementById('editForm').action = ctxPath + '/courses?act=' + (id === 0 ? 'save' : 'update');
        document.getElementById('f_id').value = id;
        document.getElementById('f_courseNo').value = courseNo || '';
        document.getElementById('f_courseName').value = courseName || '';
        document.getElementById('f_credit').value = credit || '2.0';
        document.getElementById('f_hours').value = hours || '32';
        document.getElementById('f_courseType').value = courseType || '必修';
        // 复用同一实例，避免重复创建 backdrop 导致页面点击被遮罩拦截
        bootstrap.Modal.getOrCreateInstance(document.getElementById('editModal')).show();
    }
</script>

<jsp:include page="../common/footer.jsp"/>
