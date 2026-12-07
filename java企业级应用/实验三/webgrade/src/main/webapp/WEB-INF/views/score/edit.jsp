<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 成绩矩阵录入：行内编辑分项 + AJAX 保存 + 模拟生成 + 发布 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="成绩录入"/>
</jsp:include>

<nav aria-label="breadcrumb">
    <ol class="breadcrumb small">
        <li class="breadcrumb-item"><a href="${ctx}/scores">成绩录入</a></li>
        <li class="breadcrumb-item active">${clazz.className}（${clazz.courseName}）</li>
    </ol>
</nav>

<div class="d-flex flex-wrap gap-2 mb-3">
    <button class="btn btn-sm btn-outline-warning" onclick="doGenerate()"><i class="ti ti-wand"></i> 一键模拟生成缺失分项</button>
    <button class="btn btn-sm btn-success" onclick="doPublish()"><i class="ti ti-circle-check"></i> 发布成绩</button>
    <span class="text-secondary small align-self-center">权重策略：平时 20% + 期中 20% + 实验 20% + 期末 40%（实验课自动切换 30/10/40/20）</span>
</div>

<div class="wg-card p-3">
    <table class="table wg-table table-hover align-middle" id="scoreTable">
        <thead>
        <tr>
            <th>学号</th><th>姓名</th>
            <th>平时 <small class="text-secondary">20%</small></th>
            <th>期中 <small class="text-secondary">20%</small></th>
            <th>实验 <small class="text-secondary">20%</small></th>
            <th>期末 <small class="text-secondary">40%</small></th>
            <th>总分</th><th>等级</th><th>状态</th><th class="text-end">操作</th>
        </tr>
        </thead>
        <tbody>
        <c:forEach var="s" items="${rows}">
            <tr id="row-${s.studentId}">
                <td class="font-monospace">${s.studentSno}</td>
                <td>${s.studentName}</td>
                <td><input class="form-control form-control-sm sc" style="width:76px"
                           value="${s.ordinary}" data-field="ordinary"></td>
                <td><input class="form-control form-control-sm sc" style="width:76px"
                           value="${s.mid}" data-field="mid"></td>
                <td><input class="form-control form-control-sm sc" style="width:76px"
                           value="${s.experiment}" data-field="experiment"></td>
                <td><input class="form-control form-control-sm sc" style="width:76px"
                           value="${s.finalExam}" data-field="finalExam"></td>
                <td class="fw-bold">${s.total}</td>
                <%-- 等级徽章五色语义（评审：与 s16/s19 同一映射 A绿/B蓝/C黄/D橙/F红）；已发布为常态降饱和灰描边 --%>
                <td><span class="badge ${s.gradeLevel == 'A' ? 'bg-success' : s.gradeLevel == 'B' ? 'bg-primary' : s.gradeLevel == 'C' ? 'bg-warning text-dark' : s.gradeLevel == 'D' ? 'bg-orange' : 'bg-danger'}">${s.gradeLevel}</span></td>
                <td>${s.status == 1 ? '<span class="badge bg-secondary-lt text-secondary">已发布</span>' : '<span class="badge bg-warning text-dark">草稿</span>'}</td>
                <td class="text-end">
                    <%-- 行内保存降权为描边按钮（评审：每行实底主按钮×9 行是全屏最重视觉噪音），主操作仅保留顶部「发布成绩」 --%>
                    <button class="btn btn-sm btn-outline-primary" onclick="saveRow(${s.studentId})">保存</button>
                    <span class="text-success ms-1" id="ok-${s.studentId}" style="display:none;"><i class="ti ti-check"></i></span>
                </td>
            </tr>
        </c:forEach>
        <c:if test="${empty rows}"><tr><td colspan="10" class="text-center text-secondary py-4">该班暂无学生</td></tr></c:if>
        </tbody>
    </table>
</div>

<form id="actForm" method="post" action="${ctx}/scores">
    <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
    <input type="hidden" name="classId" value="${clazz.id}">
</form>

<script>
    function saveRow(studentId) {
        const tr = document.getElementById('row-' + studentId);
        const body = { classId: ${clazz.id}, studentId: studentId };
        tr.querySelectorAll('input.sc').forEach(i => body[i.dataset.field] = i.value);
        apiPost(ctxPath + '/scores?act=saveRow', body)
            .then(() => { document.getElementById('ok-' + studentId).style.display = 'inline'; wgToast('已保存', 'success'); })
            .catch(e => wgToast(e.message, 'error'));
    }

    function doGenerate() {
        if (!confirm('确认为全班缺失分项随机生成分数？仅影响未录入的分项。')) return;
        const f = document.getElementById('actForm');
        f.action = ctxPath + '/scores?act=generate';
        f.submit();
    }

    function doPublish() {
        if (!confirm('发布后学生端立即可见，确认发布？')) return;
        const f = document.getElementById('actForm');
        f.action = ctxPath + '/scores?act=publish';
        f.submit();
    }
</script>

<jsp:include page="../common/footer.jsp"/>
