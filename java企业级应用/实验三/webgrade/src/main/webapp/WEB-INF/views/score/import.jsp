<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 成绩批量导入：CSV 上传 → 异步任务 → 进度条轮询 → 结果 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="成绩批量导入"/>
</jsp:include>

<nav aria-label="breadcrumb">
    <ol class="breadcrumb small">
        <li class="breadcrumb-item"><a href="${ctx}/scores">成绩录入</a></li>
        <li class="breadcrumb-item active">${clazz.className} · 批量导入</li>
    </ol>
</nav>

<div class="row g-4">
    <div class="col-lg-6">
        <div class="wg-card p-4">
            <h6 class="fw-bold mb-3"><i class="ti ti-upload"></i> 上传 CSV 文件</h6>
            <div class="alert alert-light border small">
                <b>格式要求</b>（UTF-8，首行表头自动跳过）：<br>
                <code class="d-block mt-2 p-2 bg-body-secondary rounded">学号,平时,期中,实验,期末<br>20230101,85,78,90,82<br>20230102,90,,75,88</code>
                分数 0~100；留空表示不录入该项；仅对<b>草稿成绩</b>生效（已发布拒绝覆盖）。
            </div>
            <form id="uploadForm">
                <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                <div class="mb-3">
                    <input type="file" class="form-control" name="file" accept=".csv" required>
                </div>
                <button type="submit" class="btn btn-primary" id="submitBtn">开始导入</button>
                <a class="btn btn-outline-secondary" href="${ctx}/scores?act=edit&classId=${clazz.id}">返回录入页</a>
            </form>
        </div>
    </div>

    <div class="col-lg-6">
        <div class="wg-card p-4" id="taskPanel" style="display:none;">
            <h6 class="fw-bold mb-3"><i class="ti ti-loader-quarter"></i> 任务进度 <span class="badge bg-secondary" id="taskStatus">PENDING</span></h6>
            <div class="progress mb-3" style="height: 14px;">
                <div class="progress-bar progress-bar-striped progress-bar-animated" id="taskBar"
                     style="width: 0%;">0%</div>
            </div>
            <div class="small text-secondary" id="taskMsg">任务已提交，正在排队 ...</div>
        </div>
    </div>
</div>

<script>
    document.getElementById('uploadForm').addEventListener('submit', async function (e) {
        e.preventDefault();
        const btn = document.getElementById('submitBtn');
        btn.disabled = true;
        const fd = new FormData(this);
        fd.append('act', 'apiSubmit');
        const resp = await fetch(ctxPath + '/scores/import?act=apiSubmit', {
            method: 'POST',
            headers: csrfHeaders(),
            body: fd
        });
        const d = await resp.json();
        if (!resp.ok || d.ok === false) {
            wgToast(d.msg || '上传失败', 'error');
            btn.disabled = false;
            return;
        }
        wgToast('任务已提交 #' + d.taskId, 'success');
        poll(d.taskId);
    });

    function poll(taskId) {
        document.getElementById('taskPanel').style.display = 'block';
        const timer = setInterval(async () => {
            const d = await apiGet(ctxPath + '/scores/import?act=apiProgress&taskId=' + taskId);
            document.getElementById('taskStatus').textContent = d.status;
            document.getElementById('taskBar').style.width = d.progress + '%';
            document.getElementById('taskBar').textContent = d.progress + '%';
            document.getElementById('taskMsg').textContent =
                '成功 ' + d.okRows + ' 行 / 失败 ' + d.failRows + ' 行　' + (d.resultMsg || '');
            if (d.status === 'SUCCESS' || d.status === 'FAILED') {
                clearInterval(timer);
                document.getElementById('taskBar').classList.remove('progress-bar-animated');
                document.getElementById('taskBar').classList.add(d.status === 'SUCCESS' ? 'bg-success' : 'bg-danger');
            }
        }, 800);
    }
</script>

<jsp:include page="../common/footer.jsp"/>
