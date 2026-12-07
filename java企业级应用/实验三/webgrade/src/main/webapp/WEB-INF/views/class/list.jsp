<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 教学班管理 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="教学班管理"/>
</jsp:include>

<div class="d-flex flex-wrap gap-2 align-items-center mb-3">
    <form class="d-flex gap-2" method="get" action="${ctx}/classes">
        <input type="text" class="form-control form-control-sm" name="keyword" placeholder="班号/班名/课程名"
               value="${keyword}" style="width: 220px;">
        <button class="btn btn-sm btn-outline-primary"><i class="ti ti-search"></i> 搜索</button>
    </form>
    <div class="ms-auto">
        <%-- 单一入口：只由 wgEdit(0) 打开弹窗。若同时挂 data-bs-toggle，点击会触发
             bootstrap 的 toggle() 与 wgEdit 的 show() 两次切换，弹窗可能开了又关 --%>
        <button class="btn btn-sm btn-primary"
                onclick="wgEdit(0)"><i class="ti ti-plus"></i> 新增教学班</button>
    </div>
</div>

<div class="wg-card p-3">
    <table class="table wg-table table-hover align-middle">
        <thead><tr><th>班号</th><th>教学班名</th><th>课程</th><th>任课教师</th><th>学期</th><th>人数/容量</th><th class="text-end">操作</th></tr></thead>
        <tbody>
        <c:forEach var="c" items="${page.rows}">
            <tr>
                <td class="font-monospace">${c.classNo}</td>
                <td>${c.className}</td>
                <td>${c.courseName}</td>
                <td>${c.teacherName}</td>
                <td>${c.term}</td>
                <td><span class="badge ${c.selectedCount >= c.capacity ? 'bg-danger' : 'bg-success'}">${c.selectedCount}/${c.capacity}</span></td>
                <td class="text-end">
                    <a class="btn btn-sm btn-outline-primary" href="${ctx}/classes?act=detail&id=${c.id}">详情/录成绩</a>
                    <button class="btn btn-sm btn-outline-secondary"
                            onclick='wgEdit(${c.id}, "${c.classNo}", "${c.className}", ${c.courseId}, ${c.teacherId}, "${c.term}", ${c.capacity})'>编辑</button>
                    <form class="d-inline wg-confirm" method="post" action="${ctx}/classes" data-msg="确认删除教学班 ${c.className}？">
                        <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                        <input type="hidden" name="act" value="delete">
                        <input type="hidden" name="id" value="${c.id}">
                        <button class="btn btn-sm btn-outline-danger">删除</button>
                    </form>
                </td>
            </tr>
        </c:forEach>
        <c:if test="${empty page.rows}"><tr><td colspan="7" class="text-center text-secondary py-4">暂无数据</td></tr></c:if>
        </tbody>
    </table>
    <jsp:include page="../common/pagination.jsp"/>
</div>

<div class="modal fade" id="editModal" tabindex="-1">
    <div class="modal-dialog modal-lg">
        <form class="modal-content" method="post" action="${ctx}/classes" id="editForm">
            <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
            <input type="hidden" name="id" id="f_id">
            <div class="modal-header"><h5 class="modal-title" id="editTitle">新增教学班</h5>
                <button type="button" class="btn-close" data-bs-dismiss="modal"></button></div>
            <div class="modal-body">
                <div class="row g-3">
                    <div class="col-4"><label class="form-label">班号 *</label>
                        <input class="form-control" name="classNo" id="f_classNo" required></div>
                    <div class="col-8"><label class="form-label">教学班名</label>
                        <input class="form-control" name="className" id="f_className"></div>
                    <div class="col-6"><label class="form-label">课程 *</label>
                        <select class="form-select" name="courseId" id="f_courseId">
                            <c:forEach var="co" items="${courses}">
                                <option value="${co.id}">${co.courseNo} ${co.courseName}</option>
                            </c:forEach>
                        </select></div>
                    <div class="col-6"><label class="form-label">任课教师 *</label>
                        <select class="form-select" name="teacherId" id="f_teacherId">
                            <c:forEach var="t" items="${teachers}">
                                <option value="${t.id}">${t.tno} ${t.name}</option>
                            </c:forEach>
                        </select></div>
                    <div class="col-6"><label class="form-label">学期</label>
                        <input class="form-control" name="term" id="f_term" value="2026-2027-1"></div>
                    <div class="col-6"><label class="form-label">容量</label>
                        <input class="form-control" name="capacity" id="f_capacity" value="60"></div>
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
    function wgEdit(id, classNo, className, courseId, teacherId, term, capacity) {
        document.getElementById('editTitle').textContent = id === 0 ? '新增教学班' : '编辑教学班';
        document.getElementById('editForm').action = ctxPath + '/classes?act=' + (id === 0 ? 'save' : 'update');
        document.getElementById('f_id').value = id;
        document.getElementById('f_classNo').value = classNo || '';
        document.getElementById('f_className').value = className || '';
        document.getElementById('f_courseId').value = courseId || '';
        document.getElementById('f_teacherId').value = teacherId || '';
        document.getElementById('f_term').value = term || '2026-2027-1';
        document.getElementById('f_capacity').value = capacity || 60;
        // 复用同一实例，避免重复创建 backdrop 导致页面点击被遮罩拦截
        bootstrap.Modal.getOrCreateInstance(document.getElementById('editModal')).show();
    }
</script>

<jsp:include page="../common/footer.jsp"/>
