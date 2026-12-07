<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="zh-CN" data-bs-theme="light">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>应用未就绪</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/static/lib/tabler.min.css">
</head>
<body class="bg-body-tertiary">
<div class="container text-center" style="max-width: 560px; margin-top: 12vh;">
    <div class="card shadow-sm">
        <div class="card-body p-5">
            <div style="font-size: 3.5rem;">🔌</div>
            <h3 class="fw-bold">数据库未就绪</h3>
            <p class="text-secondary">应用启动时无法连接 MySQL，请先启动数据库后重启应用。</p>
            <div class="text-start bg-body-secondary rounded p-3 small font-monospace">
                1. 运行 tools\mysql-start.bat 启动 MySQL<br>
                2. 重新运行 webgrade\run.bat 部署启动<br>
                <br>
                错误详情：${errMsg}
            </div>
        </div>
    </div>
</div>
</body>
</html>
