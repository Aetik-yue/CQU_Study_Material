<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%-- 公共尾部：闭合 header.jsp 打开的标签，引入脚本 --%>
    </main>

    <footer class="text-center text-secondary small pb-4">
        <i class="ti ti-brand-cpp"></i> 基于RBAC的学生成绩管理Web系统 · Java Web 单体应用（Servlet/JSP/Filter/Listener）· 2026
    </footer>
</div>
<script>const ctxPath = '${pageContext.request.contextPath}';</script>
<%-- bootstrap.bundle 提供 Modal/Dropdown/Alert 等全部交互组件；Tabler 仅用其 CSS。
     切勿再加载 tabler.min.js：它内含 Bootstrap 组件的二次实现，与 bundle 双份注册会
     一次点击创建两个 modal-backdrop，残留遮罩将拦截全页点击（已修复的卡死 bug） --%>
<script src="${pageContext.request.contextPath}/static/lib/bootstrap.bundle.min.js"></script>
<script src="${pageContext.request.contextPath}/static/js/app.js"></script>
</body>
</html>
