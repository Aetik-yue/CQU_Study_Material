<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%--
  公共头部（Tabler 1.7 换装）：html 头 + 渐变侧边动态菜单（MENU 权限驱动）+ 毛玻璃顶栏。
  使用者页面提供 param.title；内容区由页面自行书写，闭合由 footer.jsp 完成。
--%>
<c:set var="su" value="${sessionScope.currentUser}" scope="request"/>
<c:set var="ctx" value="${pageContext.request.contextPath}" scope="request"/>
<c:set var="curPath" value="${fn:substring(pageContext.request.requestURI, fn:length(ctx), 9999)}" scope="request"/>
<!DOCTYPE html>
<html lang="zh-CN" data-bs-theme="light">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <meta name="_csrf" content="${sessionScope._csrf}">
    <title>${empty param.title ? "工作台" : param.title} - 基于RBAC的学生成绩管理Web系统</title>
    <link rel="stylesheet" href="${ctx}/static/lib/tabler.min.css">
    <link rel="stylesheet" href="${ctx}/static/lib/tabler-icons-local.css">
    <link rel="stylesheet" href="${ctx}/static/css/app.css">
    <link rel="stylesheet" href="${ctx}/static/css/wg-motion.css">
</head>
<body class="wg-layout">
<div id="wgTopbar_progress"></div>

<%-- ============ 左侧动态菜单（RBAC MENU 权限驱动 + Tabler 图标） ============ --%>
<aside class="wg-sidebar">
    <div class="brand d-flex align-items-center gap-2">
        <div class="logo"><i class="ti ti-school"></i></div>
        <div>
            <div class="title"><span>学生成绩管理系统</span></div>
            <div class="sub">RBAC · Java Web 单体</div>
        </div>
    </div>
    <nav class="wg-menu">
        <c:forEach var="group" items="${menuGroups}">
            <c:if test="${not empty group.children}">
                <div class="group-label">${group.permissionName}</div>
                <c:forEach var="item" items="${group.children}">
                    <a class="item ${fn:startsWith(curPath, item.path) ? 'active' : ''}"
                       href="${ctx}${item.path}">
                        <i class="ti ${empty item.icon ? 'ti-point' : item.icon}"></i>
                        <span class="txt">${item.permissionName}</span>
                    </a>
                </c:forEach>
            </c:if>
        </c:forEach>
    </nav>
    <div class="wg-sidebar-foot">
        <span class="pulse"></span>
        <span>SYSTEM ONLINE</span>
        <span class="ver">v1.0.0</span>
    </div>
</aside>

<div class="wg-main">
    <%-- ============ 毛玻璃顶栏 ============ --%>
    <header class="wg-topbar">
        <div class="d-flex align-items-center gap-2 fw-semibold">
            <i class="ti ti-chevron-right text-secondary"></i>
            ${empty param.title ? "工作台" : param.title}
        </div>
        <div class="ms-auto d-flex align-items-center gap-2">
            <span class="d-none d-md-flex align-items-center gap-2 small text-secondary me-1">
                <span class="wg-avatar">${fn:substring(su.realName, 0, 1)}</span>
                ${su.realName}（${su.username}）
            </span>
            <a class="wg-icon-btn" href="${ctx}/notifications" title="通知中心" id="notifyBtn">
                <i class="ti ti-bell"></i>
                <span class="badge bg-danger d-none" id="notifyBadge">0</span>
            </a>
            <button class="wg-icon-btn" onclick="wgToggleTheme()" title="切换深浅色">
                <i class="ti ti-moon-stars"></i>
            </button>
            <a class="btn btn-outline-danger btn-sm d-flex align-items-center gap-1"
               href="${ctx}/login?act=logout" onclick="return confirm('确定退出登录？')">
                <i class="ti ti-logout"></i><span class="d-none d-md-inline">退出</span>
            </a>
        </div>
    </header>

    <main class="wg-content">
        <%-- flash 一次性提示 --%>
        <c:if test="${not empty flashMsg}">
            <div class="alert alert-success alert-dismissible fade show py-2 d-flex align-items-center gap-2" role="alert">
                <i class="ti ti-circle-check fs-3"></i>
                <div>${flashMsg}</div>
                <button type="button" class="btn-close ms-auto" data-bs-dismiss="alert"></button>
            </div>
        </c:if>
        <c:if test="${not empty errMsg}">
            <div class="alert alert-danger alert-dismissible fade show py-2 d-flex align-items-center gap-2" role="alert">
                <i class="ti ti-alert-circle fs-3"></i>
                <div>${errMsg}</div>
                <button type="button" class="btn-close ms-auto" data-bs-dismiss="alert"></button>
            </div>
        </c:if>
