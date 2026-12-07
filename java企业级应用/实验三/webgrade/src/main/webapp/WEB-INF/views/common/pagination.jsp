<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%--
  通用分页条。约定：request 里有 page(PageVO)，页码参数名 pageNo，
  查询条件由页面通过 param 透传（隐藏 input 由调用页保留在表单里）。
  本组件仅做链接拼接：保留当前请求的 query，替换 pageNo。
--%>
<c:set var="pg" value="${requestScope.page}"/>
<c:if test="${pg.total > 0}">
    <nav class="wg-pagination mt-3">
        <ul class="pagination pagination-sm justify-content-center mb-0">
            <%-- 上一页 --%>
            <li class="page-item ${pg.pageNo <= 1 ? 'disabled' : ''}">
                <a class="page-link" href="javascript:wgGoPage(${pg.pageNo - 1})">‹</a>
            </li>
            <%-- 页码窗口 ±2 --%>
            <c:forEach begin="1" end="${pg.pages}" var="i">
                <c:if test="${i >= pg.pageNo - 2 && i <= pg.pageNo + 2 || i == 1 || i == pg.pages}">
                    <li class="page-item ${i == pg.pageNo ? 'active' : ''}">
                        <a class="page-link" href="javascript:wgGoPage(${i})">${i}</a>
                    </li>
                </c:if>
            </c:forEach>
            <%-- 下一页 --%>
            <li class="page-item ${pg.pageNo >= pg.pages ? 'disabled' : ''}">
                <a class="page-link" href="javascript:wgGoPage(${pg.pageNo + 1})">›</a>
            </li>
        </ul>
    </nav>
    <script>
        // 保留当前查询参数，仅替换 pageNo
        function wgGoPage(n) {
            const u = new URL(location.href);
            u.searchParams.set('pageNo', n);
            location.href = u.toString();
        }
    </script>
    <div class="text-center text-secondary small mt-2">共 ${pg.total} 条 / ${pg.pages} 页</div>
</c:if>
