package com.cqu.gradecloud.security;

/**
 * 微服务全链路追踪与内部零信任网关传播请求头常量定义。
 *
 * <p>在分布式微服务架构中，外部请求统一经 {@code gradecloud-gateway} 接入：
 * 网关完成边缘 JWT 验签后，先剥离客户端可能伪造的所有内部头（防请求头注入攻击），
 * 再注入已验证的用户身份头、全链路追踪号 {@code X-Trace-Id} 以及基于时间戳的
 * HMAC-SHA256 内部信任签名 {@code X-Internal-Sign}；下游微服务与 OpenFeign
 * 调用链统一按本类常量读写。</p>
 *
 * @author 20240395严浩睿
 */
public final class TraceConstants {

    /** 全链路追踪 ID 请求头与响应头名称 */
    public static final String HEADER_TRACE_ID = "X-Trace-Id";

    /** 网关验签后向下游透传的当前登录用户 ID */
    public static final String HEADER_USER_ID = "X-User-Id";

    /** 网关验签后向下游透传的当前登录用户名 */
    public static final String HEADER_USERNAME = "X-Username";

    /** 网关验签后向下游透传的角色列表（逗号分隔快照） */
    public static final String HEADER_USER_ROLES = "X-User-Roles";

    /** 内部调用发起方服务标识（如 gradecloud-gateway / gradecloud-score） */
    public static final String HEADER_INTERNAL_CALLER = "X-Internal-Caller";

    /** 内部信任签名毫秒级时间戳（用于 5 分钟防重放时间窗校验） */
    public static final String HEADER_INTERNAL_TS = "X-Internal-Timestamp";

    /** 内部信任 HMAC-SHA256 十六进制签名串 */
    public static final String HEADER_INTERNAL_SIGN = "X-Internal-Sign";

    /** SLF4J MDC 日志上下文键名 */
    public static final String MDC_TRACE_KEY = "traceId";

    private TraceConstants() {
    }
}
