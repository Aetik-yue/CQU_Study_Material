package com.cqu.gradeboot.event;

/**
 * 审计事件 POJO（Spring Event 载荷，M2.1）。
 *
 * <p>业务写操作与鉴权失败（PermissionInterceptor / PermissionAspect）、
 * 登录成败（AuthController）、refresh 重放（RefreshTokenService）等场景发布；
 * 由 {@link AuditEventListener} 以 {@code @Async("auditExecutor")} 异步消费落库，
 * 审计失败不影响业务主流程。</p>
 *
 * <p>统一通过静态工厂 {@link #success} / {@link #fail} 创建（静态工厂模式），
 * result 约定：1 成功 0 失败（与 sys_audit_log.result 同口径）。</p>
 *
 * @author 20240395严浩睿
 */
public class AuditEvent {

    /** 操作用户 id（匿名请求为 null） */
    private final Long userId;

    /** 操作用户登录名（冗余，防用户删除后无法追溯；可为 null） */
    private final String username;

    /** 业务模块：auth / authz / score / rbac / biz ... */
    private final String module;

    /** 操作名：login / logout / refresh_replay / publish / 权限码 ... */
    private final String operation;

    /** 操作对象标识：如 classId=1、/api/students */
    private final String target;

    /** 结果：1 成功 0 失败 */
    private final Integer result;

    /** 失败原因摘要（成功为 null） */
    private final String errorMsg;

    /** 客户端 IP（兼容 IPv6） */
    private final String ip;

    /** 操作耗时（毫秒，无耗时统计场景可为 0） */
    private final Integer durationMs;

    /**
     * 私有构造：统一走静态工厂。
     *
     * @param userId     用户 id
     * @param username   登录名
     * @param module     业务模块
     * @param operation  操作名
     * @param target     操作对象
     * @param result     结果 1/0
     * @param errorMsg   失败原因
     * @param ip         客户端 IP
     * @param durationMs 耗时毫秒
     */
    private AuditEvent(Long userId, String username, String module, String operation, String target,
                       int result, String errorMsg, String ip, long durationMs) {
        this.userId = userId;
        this.username = username;
        this.module = module;
        this.operation = operation;
        this.target = target;
        this.result = result;
        this.errorMsg = errorMsg;
        this.ip = ip;
        this.durationMs = (int) durationMs;
    }

    /**
     * 成功事件工厂。
     *
     * @param userId     用户 id（可为 null）
     * @param username   登录名（可为 null）
     * @param module     业务模块
     * @param operation  操作名
     * @param target     操作对象标识
     * @param ip         客户端 IP
     * @param durationMs 耗时毫秒
     * @return result=1 的审计事件
     */
    public static AuditEvent success(Long userId, String username, String module, String operation,
                                     String target, String ip, long durationMs) {
        return new AuditEvent(userId, username, module, operation, target, 1, null, ip, durationMs);
    }

    /**
     * 失败事件工厂。
     *
     * @param userId     用户 id（可为 null）
     * @param username   登录名（可为 null）
     * @param module     业务模块
     * @param operation  操作名
     * @param target     操作对象标识
     * @param errorMsg   失败原因摘要
     * @param ip         客户端 IP
     * @param durationMs 耗时毫秒
     * @return result=0 的审计事件
     */
    public static AuditEvent fail(Long userId, String username, String module, String operation,
                                  String target, String errorMsg, String ip, long durationMs) {
        return new AuditEvent(userId, username, module, operation, target, 0, errorMsg, ip, durationMs);
    }

    /**
     * 获取用户 id。
     *
     * @return 用户 id（匿名为 null）
     */
    public Long getUserId() {
        return userId;
    }

    /**
     * 获取登录名。
     *
     * @return 登录名
     */
    public String getUsername() {
        return username;
    }

    /**
     * 获取业务模块。
     *
     * @return 模块名
     */
    public String getModule() {
        return module;
    }

    /**
     * 获取操作名。
     *
     * @return 操作名
     */
    public String getOperation() {
        return operation;
    }

    /**
     * 获取操作对象标识。
     *
     * @return 操作对象
     */
    public String getTarget() {
        return target;
    }

    /**
     * 获取结果。
     *
     * @return 1 成功 0 失败
     */
    public Integer getResult() {
        return result;
    }

    /**
     * 获取失败原因。
     *
     * @return 失败原因（成功为 null）
     */
    public String getErrorMsg() {
        return errorMsg;
    }

    /**
     * 获取客户端 IP。
     *
     * @return 客户端 IP
     */
    public String getIp() {
        return ip;
    }

    /**
     * 获取耗时毫秒。
     *
     * @return 耗时
     */
    public Integer getDurationMs() {
        return durationMs;
    }
}
