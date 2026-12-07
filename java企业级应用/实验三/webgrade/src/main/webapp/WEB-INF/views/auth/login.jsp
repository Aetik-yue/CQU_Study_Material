<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 登录页 v4：左右分栏玻璃舱体 + Aurora 极光背景（样式集中在 login.css，离线系统字体） --%>
<!DOCTYPE html>
<html lang="zh-CN" data-bs-theme="light">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <meta name="_csrf" content="${sessionScope._csrf}">
    <title>登录 - 基于RBAC的学生成绩管理Web系统</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/static/lib/tabler.min.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/static/lib/tabler-icons-local.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/static/css/app.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/static/css/wg-motion.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/static/css/login.css">
</head>
<body class="wg-login-page">

<%-- ===== 背景光效层：极光光斑 ×4 / 斜向光束 / 网格 / 噪点 / 暗角 ===== --%>
<div class="lg-bg" aria-hidden="true">
    <span class="lg-orb lg-orb-a"></span>
    <span class="lg-orb lg-orb-b"></span>
    <span class="lg-orb lg-orb-c"></span>
    <span class="lg-orb lg-orb-d"></span>
    <div class="lg-beam lg-beam-1"></div>
    <div class="lg-beam lg-beam-2"></div>
    <div class="lg-grid"></div>
    <div class="lg-noise"></div>
    <div class="lg-vignette"></div>
</div>

<main class="lg-shell">

    <%-- ===== 左栏：品牌叙事区 ===== --%>
    <section class="lg-brand">
        <div class="lg-ring lg-ring-1" aria-hidden="true"></div>
        <div class="lg-ring lg-ring-2" aria-hidden="true"></div>

        <div class="lg-brand-inner">
            <%-- 顶部徽章：同一 flex 行、统一样式与基线（评审：两枚徽章错位约 14-18px、样式不一致）；
                 原左下悬浮 pill「审计日志·事件总线」并入本行，消除其对特性卡下缘与页脚标语的遮挡 --%>
            <div class="lg-brand-chips">
                <span class="lg-brand-badge">
                    <i class="ti ti-shield-check"></i>基于 RBAC 权限模型 · Filter 鉴权链
                </span>
                <span class="lg-brand-badge lg-badge-alt">
                    <i class="ti ti-activity"></i>审计日志 · 事件总线
                </span>
            </div>
            <div class="lg-brand-logo"><i class="ti ti-school"></i></div>
            <h1 class="lg-brand-title">
                <span>学生成绩管理</span>
                <span>Web 系统</span>
            </h1>
            <p class="lg-brand-sub">
                一体化的教务成绩管理平台，覆盖账号、授权、录入与分析全流程，
                以精细的权限体系守护每一条教学数据。
            </p>

            <ul class="lg-feats">
                <li>
                    <span class="lg-feat-ico"><i class="ti ti-users-group"></i></span>
                    <div><strong>三级角色体系</strong><span class="lg-feat-desc">管理员 / 教师 / 学生精细授权</span></div>
                </li>
                <li>
                    <span class="lg-feat-ico"><i class="ti ti-shield-lock"></i></span>
                    <div><strong>声明式安全防护</strong><span class="lg-feat-desc">Filter 拦截 · CSRF 令牌 · 会话固定防御</span></div>
                </li>
                <li>
                    <span class="lg-feat-ico"><i class="ti ti-history"></i></span>
                    <div><strong>操作全程留痕</strong><span class="lg-feat-desc">关键动作异步审计，可回溯可追责</span></div>
                </li>
                <li>
                    <span class="lg-feat-ico"><i class="ti ti-chart-bar"></i></span>
                    <div><strong>成绩多维分析</strong><span class="lg-feat-desc">分布 · 排名 · 趋势一屏尽览</span></div>
                </li>
            </ul>

            <div class="lg-brand-foot">
                <span class="lg-dot"></span>Java Web 单体应用 · Servlet / JSP / Filter / Listener
            </div>
        </div>
    </section>

    <%-- ===== 右栏：登录表单区 ===== --%>
    <section class="lg-panel">
        <header class="lg-card-head">
            <div class="lg-logo"><i class="ti ti-school"></i></div>
            <h2 class="lg-welcome">欢迎回来</h2>
            <p class="lg-welcome-sub">登录以继续访问成绩管理系统</p>
        </header>

        <%-- 错误提示（保留 errMsg EL 契约） --%>
        <c:if test="${not empty errMsg}">
            <div class="lg-alert" role="alert">
                <i class="ti ti-alert-triangle"></i>
                <span>${errMsg}</span>
            </div>
        </c:if>

        <form method="post" action="${pageContext.request.contextPath}/login" class="lg-form">
            <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
            <input type="hidden" name="act" value="login">

            <div class="lg-field">
                <label class="lg-label" for="username">用户名</label>
                <div class="lg-control">
                    <i class="ti ti-user lg-ico"></i>
                    <input type="text" id="username" name="username" required autofocus
                           placeholder="admin / t001 / s001" autocomplete="username">
                </div>
            </div>

            <div class="lg-field">
                <label class="lg-label" for="password">密码</label>
                <div class="lg-control">
                    <i class="ti ti-lock lg-ico"></i>
                    <input type="password" id="password" name="password" required
                           placeholder="••••••••" autocomplete="current-password">
                </div>
            </div>

            <div class="lg-field">
                <label class="lg-label" for="captcha">验证码</label>
                <div class="lg-captcha">
                    <div class="lg-control">
                        <i class="ti ti-shield-check lg-ico"></i>
                        <input type="text" id="captcha" name="captcha" required maxlength="4"
                               placeholder="不区分大小写" autocomplete="off">
                    </div>
                    <span class="lg-captcha-box">
                        <img src="${pageContext.request.contextPath}/captcha" alt="验证码" id="captchaImg"
                             title="点击刷新"
                             onclick="this.src='${pageContext.request.contextPath}/captcha?t='+Date.now()">
                        <span class="lg-captcha-tip"><i class="ti ti-refresh"></i></span>
                    </span>
                </div>
                <p class="lg-hint"><i class="ti ti-refresh"></i>看不清？点击图片刷新验证码</p>
            </div>

            <div class="lg-row">
                <label class="lg-check" for="remember">
                    <input type="checkbox" name="remember" id="remember">
                    <span class="lg-check-box"><i class="ti ti-check"></i></span>
                    <span class="lg-check-text">7 天内免登录（记住我）</span>
                </label>
                <span class="lg-secure"><i class="ti ti-shield-lock"></i>安全连接</span>
            </div>

            <button type="submit" class="lg-submit">
                <span class="lg-submit-label"><i class="ti ti-login-2"></i>登 录 系 统</span>
            </button>

            <div class="lg-demo">
                <span class="lg-demo-title">演示账号</span>
                <div class="lg-demo-chips">
                    <span class="lg-chip"><b>admin</b>Admin@123</span>
                    <span class="lg-chip"><b>t001</b>Teacher@123</span>
                    <span class="lg-chip"><b>s001</b>Student@123</span>
                </div>
            </div>
        </form>
    </section>
</main>

<%-- 不加载 tabler.min.js：它内含 Bootstrap 组件二次实现，与 bootstrap.bundle 双份注册会一次点击创建两个 modal-backdrop --%>
</body>
</html>
