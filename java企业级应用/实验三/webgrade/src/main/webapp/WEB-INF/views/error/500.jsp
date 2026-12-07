<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="zh-CN" data-bs-theme="light">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>500 服务器错误</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/static/lib/tabler.min.css">
</head>
<body class="bg-body-tertiary">
<div class="container text-center" style="max-width: 520px; margin-top: 12vh;">
    <div class="card shadow-sm">
        <div class="card-body p-5">
            <div style="font-size: 3.5rem;">⚠️</div>
            <h3 class="fw-bold">500 · 系统繁忙</h3>
            <p class="text-secondary">
                ${empty errMsg ? "服务器开小差了，请稍后重试。" : errMsg}
            </p>
            <a class="btn btn-primary" href="${pageContext.request.contextPath}/dashboard">返回工作台</a>
        </div>
    </div>
</div>
</body>
</html>
