package com.cqu.gradeboot.security;

import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.Result;
import com.cqu.gradeboot.event.AuditEvent;
import com.cqu.gradeboot.event.AuditPublisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * URL 级权限拦截器（三级鉴权第二级：URL 级，M2.1，order=2，在 JwtAuth 之后）。
 *
 * <p>按 plan §5.1 API 权威表维护「URL 模式 + HTTP 方法 &rarr; 权限码」规则表
 * （本类 {@link #RULES}，正则匹配，顺序敏感：具体路径在前、宽前缀在后）：</p>
 * <ul>
 *   <li>命中规则且当前用户无对应权限码 &rarr; 写回 403 Result JSON +
 *       发布鉴权失败审计事件（module=authz、operation=权限码、result=0）；</li>
 *   <li>无规则命中的 /api 路径（如 /api/auth/me、未来新增模块）只要求登录
 *       （登录即可），细粒度控制交给方法上的 @RequiresPermission 切面；</li>
 *   <li>白名单路径（登录/验证码/刷新/ping）与 OPTIONS 预检直接放行。</li>
 * </ul>
 *
 * <p>规则表覆盖范围含 /api/**、/actuator/** 与 Swagger/OpenAPI 文档
 * （/v3/api-docs*、/swagger-ui* → rbac:metrics，仅 ADMIN，plan §5.1，
 * 评审整改 A4）；特例规则（/api/rank/gpa → my:score、M5 契约补齐的
 * /api/my/radar → my:score、M7.1 的 /api/warnings/{id}/handle → warn:handle）
 * 必须排在对应泛规则之前（顺序敏感：先匹配者生效），WebMvcConfig 以相同模式
 * 注册本拦截器。M7 新增端点的双登记核对：warnings（view/handle）、
 * notifications（GET 全子路径含 SSE /stream 与 /unread-count → notify:view；
 * PUT read/read-all 无规则 = 登录即可）、my/warnings（复用 my 泛规则 my:score）、
 * dashboard/stats（dashboard:view）、profile 三端点（profile:view 方法不限）。</p>
 *
 * @author 20240395严浩睿
 */
public class PermissionInterceptor implements HandlerInterceptor {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(PermissionInterceptor.class);

    /** 匿名放行白名单（与 JwtAuthInterceptor 同一份，由 WebMvcConfig 构造传入） */
    private final List<String> whitelist;

    /** Jackson 序列化器（写 403 JSON） */
    private final ObjectMapper objectMapper;

    /** 审计事件发布器（越权留痕） */
    private final AuditPublisher auditPublisher;

    /**
     * URL -> 权限码规则表（顺序敏感：先匹配者生效，具体路径必须排在宽前缀之前）。
     *
     * <p>来源：plan §5.1 API 权威表 + implement.md M2.1 PermissionInterceptor 职责。
     * method="*" 表示不限方法；GET list / POST create / PUT update / DELETE delete
     * 为 CRUD 模块通用约定。</p>
     */
    private static final List<Rule> RULES = List.of(
            // ---- 成绩（具体子路径在前，防被宽前缀吞掉）----
            new Rule("^/api/classes/[^/]+/scores$", "GET", "score:list"),
            new Rule("^/api/classes/[^/]+/scores$", "PUT", "score:edit"),
            new Rule("^/api/scores/generate$", "POST", "score:generate"),
            new Rule("^/api/scores/publish$", "POST", "score:publish"),
            new Rule("^/api/scores/template$", "*", "score:import"),
            new Rule("^/api/scores/import$", "POST", "score:import"),
            // M5 契约钉死：导出是只读操作，权限码复用 score:list（与
            // ScoreController.export 的 @RequiresPermission 双登记一致）
            new Rule("^/api/scores/export$", "*", "score:list"),
            new Rule("^/api/scores/[^/]+$", "PUT", "score:edit"),
            new Rule("^/api/scores(/.*)?$", "GET", "score:list"),
            // ---- 业务 CRUD 四模块（students/teachers/courses/classes）----
            new Rule("^/api/students$", "GET", "student:list"),
            new Rule("^/api/students$", "POST", "student:create"),
            new Rule("^/api/students/[^/]+$", "PUT", "student:update"),
            new Rule("^/api/students/[^/]+$", "DELETE", "student:delete"),
            new Rule("^/api/teachers$", "GET", "teacher:list"),
            new Rule("^/api/teachers$", "POST", "teacher:create"),
            new Rule("^/api/teachers/[^/]+$", "PUT", "teacher:update"),
            new Rule("^/api/teachers/[^/]+$", "DELETE", "teacher:delete"),
            new Rule("^/api/courses$", "GET", "course:list"),
            new Rule("^/api/courses$", "POST", "course:create"),
            new Rule("^/api/courses/[^/]+$", "PUT", "course:update"),
            new Rule("^/api/courses/[^/]+$", "DELETE", "course:delete"),
            new Rule("^/api/classes$", "GET", "class:list"),
            new Rule("^/api/classes$", "POST", "class:create"),
            new Rule("^/api/classes/[^/]+$", "PUT", "class:update"),
            new Rule("^/api/classes/[^/]+$", "DELETE", "class:delete"),
            // ---- 选课 ----
            // GET 宽规则覆盖子路径 /mine /available（评审整改 A2：学生端查询子路径
            // 同 select:list，plan §5.1 口径）；POST 仅根路径 select:select；
            // DELETE 宽规则 select:drop。顺序敏感：三条方法互斥无覆盖冲突，
            // 但 POST/DELETE 特例仍保持在宽 GET 规则之后显式登记（坑 30 双登记纪律）
            new Rule("^/api/selects(/.*)?$", "GET", "select:list"),
            new Rule("^/api/selects$", "POST", "select:select"),
            new Rule("^/api/selects(/.*)?$", "DELETE", "select:drop"),
            // ---- 统计 / 排名 / 预警 / 我的 / 通知 / 个人 / 仪表盘 ----
            new Rule("^/api/stats(/.*)?$", "GET", "stats:view"),
            // plan §5.1 特例（评审整改 A3，必须排在下方 rank 泛规则之前）：
            // 学生 GPA 排名走 my:score（STUDENT 全量授码），rank:view 仅 TEACHER/ADMIN
            new Rule("^/api/rank/gpa$", "GET", "my:score"),
            new Rule("^/api/rank(/.*)?$", "GET", "rank:view"),
            // ---- 学业预警（M7.1：handle 具体子路径规则必须排在泛 warnings 规则之前，
            //      坑 30 双登记纪律——虽然与泛 PUT 规则同码 warn:handle，显式登记防未来
            //      泛规则改码时漏覆盖；WarningController.handle 同码注解双登记）----
            new Rule("^/api/warnings/[^/]+/handle$", "PUT", "warn:handle"),
            new Rule("^/api/warnings(/.*)?$", "GET", "warn:view"),
            new Rule("^/api/warnings(/.*)?$", "PUT", "warn:handle"),
            // M5 契约补齐特例（坑 30 双登记纪律；特例顺序注释：必须排在其下
            // ^/api/my(/.*)?$ 泛规则之前——顺序敏感先匹配者生效）。学生本人雷达
            // GET /api/my/radar → my:score：/api/stats/radar/{id} 挂 stats:view
            // （仅 TEACHER/ADMIN），STUDENT 查本人雷达被拦 403，故增设本端点同码
            // my:score；当前 my 泛规则同码、行为等价，显式特例登记防泛规则未来
            // 改码时漏覆盖学生雷达
            new Rule("^/api/my/radar$", "GET", "my:score"),
            new Rule("^/api/my(/.*)?$", "GET", "my:score"),
            // ---- 通知中心（M7.2）----
            // GET 宽规则覆盖 /notifications 列表、/unread-count 未读数、/stream SSE 流
            // （坑 11：SSE 的 ?access_token= 口子在 JwtAuthInterceptor 特判，权限码
            // 与列表同码 notify:view；NotificationController 三个 GET 方法同码双登记）。
            // PUT /{id}/read 与 /read-all <strong>无规则</strong> = 登录即可（契约钉死：
            // 已读是个人轻量操作，本人强制由 NotificationService 内 user_id 保证；
            // 不挂 @RequiresPermission——挂任何码都与"登录即可"冲突）
            new Rule("^/api/notifications(/.*)?$", "GET", "notify:view"),
            // ---- 个人中心 / 仪表盘（M7.3）----
            // profile 方法不限（"*"）：GET 查询 / PUT 资料 / PUT 改密三端点同码
            // profile:view（三角色种子均授，等同登录即可 + Service 本人强制）；
            // dashboard 仅 GET（stats），三角色同授 dashboard:view（卡片按角色裁剪）
            new Rule("^/api/profile(/.*)?$", "*", "profile:view"),
            new Rule("^/api/dashboard(/.*)?$", "GET", "dashboard:view"),
            // ---- RBAC 管理 / 任务 / actuator ----
            new Rule("^/api/rbac/users(/.*)?$", "*", "rbac:user"),
            new Rule("^/api/rbac/roles(/.*)?$", "*", "rbac:role"),
            new Rule("^/api/rbac/permissions(/.*)?$", "*", "rbac:perm"),
            new Rule("^/api/rbac/resources(/.*)?$", "*", "rbac:res"),
            new Rule("^/api/rbac/audits(/.*)?$", "*", "rbac:audit"),
            // M34 收尾清理：删除原 ^/api/rbac/tasks(/.*)? 死规则——前端任务页已改走
            // /api/tasks（下方现役规则），且 rbac 包内从未有 /api/rbac/tasks 控制器
            // 路由（TaskController 映射 /api/tasks），该规则永不命中，徒增维护噪音
            // M6 新增：任务取消（具体子路径排在宽规则之前——双登记纪律坑 30；
            // 下方 GET 宽规则不匹配 POST，但显式登记防未来 method 放宽成 "*" 时
            // 子路径被吞；TaskController.cancel 同码 @RequiresPermission 双登记）
            new Rule("^/api/tasks/[^/]+/cancel$", "POST", "rbac:task"),
            new Rule("^/api/tasks(/.*)?$", "GET", "rbac:task"),
            new Rule("^/actuator(/.*)?$", "*", "rbac:metrics"),
            // ---- Swagger/OpenAPI 文档（评审整改 A4，对齐 plan §5.1：仅 ADMIN，权限码 rbac:metrics）----
            new Rule("^/v3/api-docs.*", "GET", "rbac:metrics"),
            new Rule("^/swagger-ui.*", "GET", "rbac:metrics"));

    /**
     * 构造注入（由 WebMvcConfig 创建实例）。
     *
     * @param objectMapper    Jackson 序列化器
     * @param auditPublisher  审计事件发布器
     * @param whitelist       匿名放行白名单
     */
    public PermissionInterceptor(ObjectMapper objectMapper, AuditPublisher auditPublisher,
                                 List<String> whitelist) {
        this.objectMapper = objectMapper;
        this.auditPublisher = auditPublisher;
        this.whitelist = whitelist;
    }

    /**
     * 规则表权限码集合（包可见，M8 坑 30 机制化守卫专用读取口）。
     *
     * <p><strong>为什么存在这个方法</strong>：附录A 坑 30 的"双登记"纪律
     * （URL 规则表与 {@code @RequiresPermission} 注解两处同步）此前只能靠
     * 人工 review 保证；M8 以 {@code PermissionRulesConsistencyTest} 把它
     * <strong>机制化</strong>——反射扫描全部 Controller 方法的注解码集合，
     * 逐个断言能在本方法返回的规则码集合中找到对应 URL 规则（或显式豁免），
     * 新端点漏登记 URL 规则时测试即红，纪律不再依赖人的记性。</p>
     *
     * <p>口径说明：只暴露<strong>码集合</strong>这一最小必要信息（不暴露
     * {@link Rule} 内部结构与匹配逻辑，规则表本身仍私有不可变）；生产运行
     * 期无任何调用方（仅测试同包访问），对运行行为零影响。</p>
     *
     * @return RULES 中出现的全部权限码（去重，不可变集合）
     */
    static Set<String> ruleCodesForConsistencyGuard() {
        Set<String> codes = new TreeSet<>();
        for (Rule rule : RULES) {
            codes.add(rule.code());
        }
        return Collections.unmodifiableSet(codes);
    }

    /**
     * 请求前鉴权：按规则表校验 URL 级权限码。
     *
     * @param request  当前请求
     * @param response 当前响应
     * @param handler  目标处理器
     * @return true 放行；false 已写回 403 JSON
     * @throws Exception 写响应失败等 IO 异常
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        long begin = System.nanoTime(); // 越权审计真实耗时起点（评审整改 A9：以实际耗时替代 0L）
        // OPTIONS 预检与匿名白名单放行（登录/验证码/刷新在 JwtAuth 已放行，此处跳过权限判定）
        if ("OPTIONS".equalsIgnoreCase(request.getMethod()) || whitelist.contains(request.getRequestURI())) {
            return true;
        }
        String uri = request.getRequestURI();
        Rule matched = match(uri, request.getMethod());
        if (matched == null) {
            // 无规则命中：登录即可（JwtAuth 已保证 UserContext 存在），细粒度交给 AOP 切面
            return true;
        }
        LoginUser user = UserContext.getRequired(); // 双保险：理论上 JwtAuth 已注入
        if (user.hasPermission(matched.code())) {
            return true;
        }
        // 越权：审计留痕（module=authz、operation=权限码、result=0，耗时真实计时）+ 403 JSON
        auditPublisher.publish(AuditEvent.fail(user.getUserId(), user.getUsername(), "authz",
                matched.code(), request.getMethod() + " " + uri,
                "url permission denied: " + matched.code(), auditPublisher.currentIp(),
                (System.nanoTime() - begin) / 1_000_000L));
        return write403(response);
    }

    /**
     * 按规则表匹配 URI 与 HTTP 方法（顺序敏感，首个命中生效）。
     *
     * @param uri    请求 URI
     * @param method HTTP 方法
     * @return 命中的规则；无命中返回 null
     */
    private Rule match(String uri, String method) {
        for (Rule rule : RULES) {
            if (rule.pattern().matcher(uri).matches()
                    && ("*".equals(rule.method()) || rule.method().equalsIgnoreCase(method))) {
                return rule;
            }
        }
        return null;
    }

    /**
     * 写回 403 Result JSON。
     *
     * @param response 当前响应
     * @return 恒 false（终结请求）
     * @throws IOException 写响应失败
     */
    private boolean write403(HttpServletResponse response) throws IOException {
        log.debug("[authz] url permission denied");
        response.setStatus(ErrorCode.FORBIDDEN.getCode());
        response.setContentType("application/json;charset=UTF-8");
        objectMapper.writeValue(response.getWriter(), Result.fail(ErrorCode.FORBIDDEN));
        return false;
    }

    /**
     * 规则条目（不可变 record）：URI 正则 + HTTP 方法 + 权限码。
     *
     * @param pattern URI 匹配正则（预编译）
     * @param method  HTTP 方法（"*" 不限）
     * @param code    所需权限码
     * @author 20240395严浩睿
     */
    private record Rule(Pattern pattern, String method, String code) {

        /**
         * 便捷构造：正则字符串自动预编译。
         *
         * @param regex  URI 正则
         * @param method HTTP 方法
         * @param code   权限码
         */
        private Rule(String regex, String method, String code) {
            this(Pattern.compile(regex), method, code);
        }
    }
}
