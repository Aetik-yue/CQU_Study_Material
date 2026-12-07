<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- 个人中心：资料 + 改密码 --%>
<jsp:include page="../common/header.jsp">
    <jsp:param name="title" value="个人中心"/>
</jsp:include>

<div class="row g-4">
    <div class="col-lg-6">
        <div class="wg-card p-4">
            <h6 class="fw-bold mb-3"><i class="ti ti-user"></i> 基本信息</h6>
            <div class="mb-2 small text-secondary">用户名：<span class="fw-bold">${me.username}</span>　角色：
                <c:forEach var="r" items="${myRoles}"><span class="badge bg-primary">${r.roleName}</span></c:forEach>
            </div>
            <form method="post" action="${ctx}/profile">
                <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                <input type="hidden" name="act" value="saveProfile">
                <div class="mb-3"><label class="form-label">姓名</label>
                    <input class="form-control" name="realName" value="${me.realName}"></div>
                <div class="mb-3"><label class="form-label">邮箱</label>
                    <input class="form-control" name="email" value="${me.email}" placeholder="未设置邮箱"></div>
                <div class="mb-3"><label class="form-label">电话</label>
                    <input class="form-control" name="phone" value="${me.phone}" placeholder="未设置电话"></div>
                <button class="btn btn-primary">保存资料</button>
            </form>
        </div>
    </div>
    <div class="col-lg-6">
        <div class="wg-card p-4">
            <h6 class="fw-bold mb-3"><i class="ti ti-key"></i> 修改密码</h6>
            <form method="post" action="${ctx}/profile">
                <input type="hidden" name="_csrf" value="${sessionScope._csrf}">
                <input type="hidden" name="act" value="changePwd">
                <div class="mb-3"><label class="form-label">旧密码</label>
                    <input class="form-control" type="password" name="oldPassword" required></div>
                <div class="mb-3"><label class="form-label">新密码（≥6 位）</label>
                    <input class="form-control" type="password" name="newPassword" required minlength="6"></div>
                <button class="btn btn-warning">修改密码</button>
            </form>
        </div>
    </div>
</div>

<jsp:include page="../common/footer.jsp"/>
