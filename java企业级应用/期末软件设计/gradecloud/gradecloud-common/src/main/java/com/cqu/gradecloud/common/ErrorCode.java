package com.cqu.gradecloud.common;

/**
 * 统一业务与微服务治理错误码枚举。
 *
 * <p>在实验四错误码基础上新增分布式网关限流（429）与微服务熔断降级（503）语义，
 * HTTP 状态码与响应体 {@code code} 保持一致。</p>
 *
 * @author 20240395严浩睿
 */
public enum ErrorCode {

    /** 未认证：未登录、token 缺失或已失效 */
    UNAUTHORIZED(401, "未登录或凭证已失效"),

    /** 禁止访问：已登录但缺少所需权限或绕过网关直连被拒 */
    FORBIDDEN(403, "没有访问权限"),

    /** 资源不存在 */
    NOT_FOUND(404, "资源不存在"),

    /** 请求方法不支持 */
    METHOD_NOT_ALLOWED(405, "请求方法不支持"),

    /** 请求参数错误 */
    BAD_REQUEST(400, "请求参数错误"),

    /** 登录锁定：连续失败次数过多 */
    LOGIN_LOCKED(423, "登录失败次数过多，账号已被临时锁定"),

    /** 数据冲突：唯一键重复、并发修改等 */
    CONFLICT(409, "数据冲突"),

    /** 网关令牌桶限流触发 */
    TOO_MANY_REQUESTS(429, "请求过于频繁，请稍后再试"),

    /** 下游微服务熔断或不可用 */
    SERVICE_UNAVAILABLE(503, "下游微服务繁忙或熔断降级中，请稍后重试"),

    /** 服务器内部错误 */
    SERVER_ERROR(500, "服务器内部错误");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    /**
     * 按数字状态码反查枚举，未命中时兜底 {@link #SERVICE_UNAVAILABLE}。
     */
    public static ErrorCode from(int code) {
        for (ErrorCode ec : values()) {
            if (ec.code == code) {
                return ec;
            }
        }
        return SERVICE_UNAVAILABLE;
    }
}
